package com.irochi.simplebookreader.app.common

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The app's icons. Each is a picture kept as an SVG file ([SvgArt]): outlines with round ends and
 * corners, on 24 squares, with nothing filled but a dot here and there and the bookmark of a place
 * that is marked. To change an icon, change its file.
 */
internal object LineIcons {
    val Close by lazy { icon("35a-close") }
    val Pin by lazy { icon("39a-pin") }
    val Check by lazy { icon("19c-done-check") }
    val Add by lazy { icon("35c-slider-plus") }
    val Back by lazy { icon("27-back", mirrored = true) }
    val Before by lazy { icon("19a-previous-page", mirrored = true) }
    val Next by lazy { icon("19b-next-page", mirrored = true) }
    val Home by lazy { icon("39f-home") }
    val Search by lazy { icon("39b-search") }
    val Edit by lazy { icon("31-mode-annotating") }
    val Delete by lazy { icon("39d-delete") }
    val Contents by lazy { icon("28-contents") }
    val Pages by lazy { icon("39c-pages") }
    val More by lazy { icon("33-more") }
    val Bookmark by lazy { icon("29a-bookmark") }
    val BookmarkMarked by lazy { icon("29b-bookmark-marked") }
    val Lock by lazy { icon("32b-lock-closed") }
    val LockOpen by lazy { icon("32a-lock-open") }
    val Export by lazy { icon("39e-export") }
    val Settings by lazy { icon("34-settings") }
}

/** The picture in [file] as an icon. [mirrored], it turns round where writing runs from right to left. */
private fun icon(file: String, mirrored: Boolean = false): ImageVector = iconOf(SvgArt.named(file), file, mirrored)

/** [art] as an icon called [name]. */
internal fun iconOf(art: SvgArt, name: String, mirrored: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(name, art.wide.dp, art.tall.dp, art.wide, art.tall, autoMirror = mirrored)
    art.parts.forEach { builder.add(it) }
    return builder.build()
}

private fun ImageVector.Builder.add(part: SvgPart) {
    part.turns.forEach { turned(it) }
    val look = part.look
    addPath(
        pathData = PathParser().parsePathString(part.outline).toNodes(),
        pathFillType = if (look.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        fill = look.fill?.let { part.brush(it) { color -> color } },
        fillAlpha = look.fillFaint,
        stroke = look.stroke?.let { part.brush(it) { color -> color } },
        strokeAlpha = look.strokeFaint,
        strokeLineWidth = look.line.wide,
        strokeLineCap = look.line.cap,
        strokeLineJoin = look.line.join,
        strokeLineMiter = look.line.miter,
    )
    repeat(part.turns.size) { clearGroup() }
}

/** Opens a group that turns what is put in it as [turn] says. */
private fun ImageVector.Builder.turned(turn: SvgTurn) = when (turn) {
    is SvgTurn.Rotate -> addGroup(rotate = turn.degrees, pivotX = turn.about.x, pivotY = turn.about.y)
    is SvgTurn.Move -> addGroup(translationX = turn.by.x, translationY = turn.by.y)
    is SvgTurn.Scale -> addGroup(scaleX = turn.across, scaleY = turn.down)
}
