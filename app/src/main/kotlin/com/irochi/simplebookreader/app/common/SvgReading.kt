package com.irochi.simplebookreader.app.common

import android.util.Xml
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import java.io.InputStream
import org.xmlpull.v1.XmlPullParser

/** Reads the SVG file [name] [from] its text. */
internal fun readSvg(name: String, from: InputStream): SvgArt = SvgReading(name).read(from)

/**
 * What an element hands down to those inside it: how they are painted unless they say otherwise,
 * how they are turned, and how faint they are.
 */
private class Handed(val looks: Map<String, String>, val turns: List<SvgTurn>, val faint: Float) {
    fun with(said: Map<String, String>) = Handed(
        looks + said.filterKeys { it in HANDED_DOWN },
        turns + turnsOf(said["transform"].orEmpty()),
        faint * (said["opacity"]?.toFloat() ?: 1f),
    )
}

/** A shape as it is written, before every gradient it may name has been read. */
private class Written(val outline: String, val handed: Handed)

/** A gradient being read: what it says of itself, and the stops found in it so far. */
private class Grading(private val said: Map<String, String>) {
    val id = said.getValue("id")
    val stops = mutableListOf<Pair<Float, Color>>()

    fun graded() = SvgPaint.Graded(
        from = Offset(at("x1", 0f), at("y1", 0f)),
        to = Offset(at("x2", 1f), at("y2", 0f)),
        boxed = said["gradientUnits"] != "userSpaceOnUse",
        stops = stops.toList(),
    )

    private fun at(name: String, unsaid: Float) = said[name]?.toFloat() ?: unsaid
}

private class SvgReading(private val name: String) {
    private val open = ArrayDeque<Handed>()
    private val written = mutableListOf<Written>()
    private val gradients = mutableMapOf<String, SvgPaint.Graded>()
    private var grading: Grading? = null
    private var top: Map<String, String> = emptyMap()

    fun read(from: InputStream): SvgArt {
        val parser = Xml.newPullParser().apply { setInput(from, null) }
        var found = parser.eventType
        while (found != XmlPullParser.END_DOCUMENT) {
            if (found == XmlPullParser.START_TAG) opened(parser.name, attributesOf(parser))
            if (found == XmlPullParser.END_TAG) closed(parser.name)
            found = parser.next()
        }
        val room = numbersIn(top["viewBox"] ?: error("$name: no viewBox"))
        return SvgArt(room[2], room[ROOM_TALL], written.map(::partOf), top["data-ink"]?.let(::colorOf))
    }

    private fun opened(element: String, said: Map<String, String>) {
        val handed = (open.lastOrNull() ?: Handed(emptyMap(), emptyList(), 1f)).with(said)
        open.addLast(handed)
        when (element) {
            "svg" -> top = said
            "linearGradient" -> grading = Grading(said)
            "stop" -> grading?.let { it.stops += stopOf(said) }
            in SHAPES -> written += Written(outlineOf(element, said), handed)
            !in PASSED_BY -> error("$name: <$element> cannot be drawn")
        }
    }

    private fun closed(element: String) {
        open.removeLast()
        if (element == "linearGradient") grading?.let { gradients[it.id] = it.graded() }
    }

    private fun partOf(shape: Written): SvgPart {
        val looks = shape.handed.looks
        val look = SvgLook(
            fill = paintOf(looks["fill"] ?: BLACK),
            fillFaint = shape.handed.faint * (looks["fill-opacity"]?.toFloat() ?: 1f),
            stroke = paintOf(looks["stroke"] ?: NONE),
            strokeFaint = shape.handed.faint,
            line = lineOf(looks),
            evenOdd = looks["fill-rule"] == "evenodd",
        )
        return SvgPart(shape.outline, shape.handed.turns, look)
    }

    private fun paintOf(said: String): SvgPaint? = when {
        said == NONE -> null
        said.startsWith(NAMED) -> gradients[said.removeSurrounding(NAMED, ")")] ?: error("$name: no gradient $said")
        else -> SvgPaint.Plain(colorOf(said))
    }
}

private fun attributesOf(parser: XmlPullParser): Map<String, String> =
    (0 until parser.attributeCount).associate { parser.getAttributeName(it) to parser.getAttributeValue(it) }

private fun lineOf(looks: Map<String, String>) = SvgLine(
    wide = looks["stroke-width"]?.toFloat() ?: 1f,
    cap = CAPS[looks["stroke-linecap"]] ?: StrokeCap.Butt,
    join = JOINS[looks["stroke-linejoin"]] ?: StrokeJoin.Miter,
    miter = looks["stroke-miterlimit"]?.toFloat() ?: MITER,
    dashes = numbersIn(looks["stroke-dasharray"].orEmpty()),
)

/** A stop of a gradient: how far along it lies, as a part of one or in hundredths, and its colour. */
private fun stopOf(said: Map<String, String>): Pair<Float, Color> {
    val at = said.getValue("offset")
    val along = if (at.endsWith("%")) at.dropLast(1).toFloat() / HUNDRED else at.toFloat()
    return along to colorOf(said.getValue("stop-color")).copy(alpha = said["stop-opacity"]?.toFloat() ?: 1f)
}

/** A colour written as `#RRGGBB`, the one way the pictures write a colour. */
internal fun colorOf(said: String): Color {
    require(said.startsWith("#") && said.length == HEX_LONG) { "A colour is written #RRGGBB, not $said" }
    return Color(OPAQUE or said.drop(1).toLong(HEX))
}

/** The numbers in [written], which has spaces or commas between them. */
internal fun numbersIn(written: String): List<Float> =
    written.split(BETWEEN).filter { it.isNotBlank() }.map { it.toFloat() }

/** What a `transform` says, in the order it says it. */
internal fun turnsOf(written: String): List<SvgTurn> = TURN.findAll(written).map { found ->
    val by = numbersIn(found.groupValues[2])
    when (found.groupValues[1]) {
        "rotate" -> SvgTurn.Rotate(by[0], Offset(by.getOrElse(1) { 0f }, by.getOrElse(2) { 0f }))
        "translate" -> SvgTurn.Move(Offset(by[0], by.getOrElse(1) { 0f }))
        "scale" -> SvgTurn.Scale(by[0], by.getOrElse(1) { by[0] })
        else -> error("${found.value} is not a turn that can be made")
    }
}.toList()

private val TURN = Regex("""(\w+)\(([^)]*)\)""")
private val BETWEEN = Regex("""[,\s]+""")

/** What an element inside another is painted with when it does not say. */
private val HANDED_DOWN = setOf(
    "fill", "fill-opacity", "fill-rule", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin",
    "stroke-miterlimit", "stroke-dasharray",
)
private val SHAPES = setOf("path", "line", "polyline", "rect", "circle")

/** Elements that draw nothing themselves. A shadow is one: the pictures are drawn without it. */
private val PASSED_BY = setOf("g", "defs", "filter", "feDropShadow")
private val CAPS = mapOf("round" to StrokeCap.Round, "square" to StrokeCap.Square)
private val JOINS = mapOf("round" to StrokeJoin.Round, "bevel" to StrokeJoin.Bevel)
private const val NONE = "none"
private const val BLACK = "#000000"
private const val NAMED = "url(#"
private const val MITER = 4f
private const val HUNDRED = 100f
private const val ROOM_TALL = 3
private const val HEX = 16
private const val HEX_LONG = 7
private const val OPAQUE = 0xFF000000
