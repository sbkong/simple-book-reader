package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SharedStrokesTest {
    private val book = SharedBook("Alice", null)
    private val stamp = SetStamp("set-1", 0)
    private val at = EpubLocation("{\"href\":\"OEBPS/ch1.xhtml\",\"text\":\"a \\\"quoted\\\" word\"}", 0.25f)
    private val points = listOf(PagePoint(0f, 0f), PagePoint(1f, 0.25f), PagePoint(0.5f, 1f))
    private val brush = Stroke(points, InkColor(0xFF1447FF.toInt()), 0.06f, PenKind.BRUSH, listOf(0.1f, 0.5f, 0.9f))
    private val set = EpubTypography(120, EpubFont.SERIF, LineSpacing.WIDE)
    private val drawn = TiedStroke("st-1", at, InkFrame(2f, -0.5f, 5f), brush, set, 1_697_296_408_000)
    private val plain = drawn.copy(id = "st-2", stroke = brush.copy(kind = PenKind.TAPE), setAs = null, createdAt = 7)
    private val highlight = SharedHighlight(
        "hl-1",
        SharedPassage("OEBPS/ch1.xhtml", "white rabbit", "a ", " ran", 0.25f),
        HighlightColor.YELLOW,
        null,
        null,
        6_000,
    )

    private fun written(strokes: List<TiedStroke>, highlights: List<SharedHighlight> = emptyList()) =
        encodeAnnotationSet(book, highlights, stamp, strokes = strokes)

    @Test
    fun `strokes drawn by hand come back from the file as they went into it`() {
        assertEquals(listOf(drawn, plain), decodeStrokes(written(listOf(drawn, plain))))
    }

    @Test
    fun `they are not among the annotations other readers read, and those are read as ever`() {
        val file = written(listOf(drawn), listOf(highlight))

        assertEquals(1, Json.parseToJsonElement(file).jsonObject.getValue("items").jsonArray.size)
        assertEquals(listOf(highlight), decodeAnnotationSet(file))
        assertEquals(emptyList<SharedBookmark>(), decodeBookmarks(file))
    }

    @Test
    fun `a file with none drawn says nothing of strokes, and none are read from it or from what is no file`() {
        val bare = written(emptyList(), listOf(highlight))

        assertFalse(STROKES in Json.parseToJsonElement(bare).jsonObject)
        assertTrue(decodeStrokes(bare).isEmpty())
        assertTrue(decodeStrokes("not a file at all").isEmpty())
        assertTrue(decodeStrokes("{\"type\":\"Something else\",\"$STROKES\":[{}]}").isEmpty())
    }

    private fun carrying(file: JsonObject, strokes: List<JsonElement>) =
        JsonObject(file + (STROKES to JsonArray(strokes))).toString()

    @Test
    fun `a stroke that cannot be read is left out and the others are kept`() {
        val file = Json.parseToJsonElement(written(listOf(drawn, plain))).jsonObject
        fun with(change: (MutableMap<String, JsonElement>) -> Unit): String {
            val strokes = file.getValue(STROKES).jsonArray.toMutableList()
            strokes[0] = JsonObject(strokes[0].jsonObject.toMutableMap().also(change))
            return carrying(file, strokes)
        }
        val text = JsonPrimitive("neither a line nor a number")
        val number = JsonPrimitive(0)

        assertEquals(listOf(plain), decodeStrokes(with { it["stroke"] = text }), "a line that is none")
        assertEquals(listOf(plain), decodeStrokes(with { it.remove("id") }), "no name")
        assertEquals(listOf(plain), decodeStrokes(with { it.remove("locator") }), "no place")
        assertEquals(listOf(plain), decodeStrokes(with { it["side"] = number }), "a frame of no size")
        assertEquals(listOf(plain), decodeStrokes(with { it["left"] = text }), "a frame nowhere")
    }

    @Test
    fun `how the text was set is kept only when all of it can be read`() {
        val file = Json.parseToJsonElement(written(listOf(drawn))).jsonObject
        fun with(key: String, value: JsonElement): String {
            val stroke = JsonObject(file.getValue(STROKES).jsonArray[0].jsonObject + (key to value))
            return carrying(file, listOf(stroke))
        }
        val unset = listOf(drawn.copy(setAs = null))

        assertEquals(unset, decodeStrokes(with("setFont", JsonPrimitive("A FONT OF LATER"))))
        assertEquals(unset, decodeStrokes(with("setSpacing", JsonPrimitive("WIDER STILL"))))
        assertEquals(unset, decodeStrokes(with("setSize", JsonPrimitive(5000))))
        assertEquals(unset, decodeStrokes(with("setSize", JsonPrimitive("large"))))
    }

    @Test
    fun `a stroke is in the file its place names, and in none where the place names none`() {
        assertEquals("OEBPS/ch1.xhtml", drawn.file)
        assertEquals(null, drawn.copy(location = EpubLocation("{}", 0.5f)).file)
        assertEquals(null, drawn.copy(location = EpubLocation("no place at all", 0.5f)).file)
        assertEquals(null, drawn.copy(location = EpubLocation("[1]", 0.5f)).file)
    }
}
