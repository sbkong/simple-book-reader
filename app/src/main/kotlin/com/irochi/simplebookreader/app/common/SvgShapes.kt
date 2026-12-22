package com.irochi.simplebookreader.app.common

/**
 * The outline of the shape [element] with what it [said] of itself, written as a path is, so that
 * every shape is drawn the one way.
 */
internal fun outlineOf(element: String, said: Map<String, String>): String {
    val at = { name: String -> said[name]?.toFloat() ?: 0f }
    return when (element) {
        "line" -> "M${at("x1")} ${at("y1")} L${at("x2")} ${at("y2")}"
        "polyline" -> "M" + said.getValue("points").trim().split(GAP).joinToString(" L")
        "circle" -> circle(at("cx"), at("cy"), at("r"))
        "rect" -> rectangle(Corner(at("x"), at("y")), at("width"), at("height"), at("rx"))
        else -> said.getValue("d")
    }
}

private class Corner(val x: Float, val y: Float)

/** A circle as two half turns. */
private fun circle(x: Float, y: Float, r: Float) =
    "M${x - r} $y a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-(2 * r)} 0 Z"

/** A rectangle from its upper left corner, clockwise, its corners round by [r] when that is more than nothing. */
private fun rectangle(from: Corner, wide: Float, tall: Float, r: Float): String {
    val round = { across: Float, down: Float -> if (r > 0f) "a$r $r 0 0 1 $across $down " else "" }
    return "M${from.x + r} ${from.y} h${wide - 2 * r} ${round(r, r)}v${tall - 2 * r} ${round(-r, r)}" +
        "h${2 * r - wide} ${round(-r, -r)}v${2 * r - tall} ${round(r, -r)}Z"
}

private val GAP = Regex("""\s+""")
