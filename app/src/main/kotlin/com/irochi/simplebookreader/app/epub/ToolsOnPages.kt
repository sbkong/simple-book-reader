package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.LocalPointedOut
import com.irochi.simplebookreader.app.annotate.ToolbarActions
import com.irochi.simplebookreader.app.reader.Clear
import com.irochi.simplebookreader.app.reader.PagesWithTools
import com.irochi.simplebookreader.app.reader.Tooled
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.other

/** Whether the reader is drawing on the book just now. */
internal val EpubDrawn?.on: Boolean get() = this?.annotating?.on == true

/** The desk as it stands, where drawing is offered. */
@Composable
internal fun deskOf(drawn: EpubDrawn?): DeskState? = drawn?.desk?.state?.collectAsStateWithLifecycle()?.value

/** What is drawn on the book and the desk as it stands, where drawing is offered, and whether the bar below is out. */
internal class Tools(val drawn: EpubDrawn?, val desk: DeskState?, val bars: Boolean)

/** How the tool box turns the pages: toward a side, and the side the book goes on toward. */
internal class BoxTurns(val onTurn: (Side) -> Unit, val forward: () -> Side)

/**
 * The pages with the tool box of a book with pages around them, where drawing is offered. Its
 * arrows turn the pages as the book goes, and what it does to "this page" it does to the screen.
 */
@Composable
internal fun WithTools(tools: Tools, turns: BoxTurns, pages: @Composable BoxScope.() -> Unit) {
    val drawn = tools.drawn
    val desk = tools.desk
    if (drawn == null || desk == null) {
        Box(Modifier.fillMaxSize(), content = pages)
    } else {
        val actions = ToolbarActions(
            onPrevious = { turns.onTurn(turns.forward().other) },
            onNext = { turns.onTurn(turns.forward()) },
            onDone = drawn.annotating::finish,
            page = { InkScreen.PAGE },
        )
        PagesWithTools(Tooled(drawn.desk, desk, drawn.annotating, actions, Clear(tools.bars)), pages)
    }
}

/** Whether a pen turns the pages being read as a finger does: so it is until the reader keeps it for writing. */
internal fun penTurnsOf(desk: DeskState?): Boolean = desk?.pens?.penTurns ?: true

/**
 * What a pen and drawing are to the pages: whether a pen turns them as a finger does, and what
 * drawing takes of their touches.
 */
internal class PenOnPages(val turns: Boolean, val inkTakes: (Landed) -> TakenTouch?)

/** What drawing takes of the touches that land on the pages being read; nothing where drawing is not offered. */
internal fun takenOf(drawn: EpubDrawn?): (Landed) -> TakenTouch? = drawn?.whileRead?.let { it::takes } ?: { null }

/** The strokes on the screen of the book open in [session]: those drawn on it, or none where drawing is not offered. */
@Composable
internal fun inkedOf(drawn: EpubDrawn?, session: EpubSession): StrokesOnScreen =
    drawn?.inked ?: remember(session) { StrokesOnScreen(session.ink) }

/** While it is drawn on, the screen is the desk's page; while it is read, the kept lines only lie on it. */
@Composable
internal fun BoxScope.InkOnPages(tools: Tools, asks: DrawnOnAsks, inked: StrokesOnScreen) {
    val drawnOn = tools.drawn?.takeIf { it.annotating.on }
    tools.drawn?.let { PointingOutDrawn(it) }
    CompositionLocalProvider(LocalPointedOut provides tools.drawn?.pointed) {
        if (drawnOn != null && tools.desk != null) DrawnOnPages(drawnOn, tools.desk, asks) else KeptInk(inked)
    }
}

/** Every stroke kept in the book, as far as is known just now; none where drawing is not offered. */
internal fun strokesOf(drawn: EpubDrawn?): List<TiedStroke> = drawn?.inked?.kept.orEmpty()
