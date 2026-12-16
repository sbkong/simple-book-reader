package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnnotationSetTest {
    private val book = SharedBook("Alice", "urn:isbn:1234567890")
    private val noted = SharedHighlight(
        id = "0b0e4b3a-0000-4000-8000-000000000001",
        passage = SharedPassage("OEBPS/ch1.xhtml", "a \"white\" rabbit", prefix = "saw ", suffix = " run", 0.25f),
        color = HighlightColor.GREEN,
        note = "Who is late?",
        chapter = "Down the Rabbit-Hole",
        createdAt = 1_697_296_408_000,
    )
    private val plain = SharedHighlight(
        id = "0b0e4b3a-0000-4000-8000-000000000002",
        passage = SharedPassage("OEBPS/ch2.xhtml", "pool of tears", prefix = "", suffix = "", progression = null),
        color = HighlightColor.YELLOW,
        note = null,
        chapter = null,
        createdAt = 1_697_296_409_000,
    )

    private fun written(vararg highlights: SharedHighlight): JsonObject =
        Json.parseToJsonElement(encodeAnnotationSet(book, highlights.toList(), SetStamp("set-1", 1_700_000_000_000)))
            .jsonObject

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun `a set says what it is and which book it is about`() {
        val set = written(noted)

        assertEquals("http://www.w3.org/ns/anno.jsonld", set.text("@context"))
        assertEquals("urn:uuid:set-1", set.text("id"))
        assertEquals("AnnotationSet", set.text("type"))
        assertEquals("2023-11-14T22:13:20Z", set.text("generated"))
        assertEquals("Alice", set.text("title"))
        val generator = set.getValue("generator").jsonObject
        assertEquals("Software", generator.text("type"))
        assertTrue(generator.text("name").isNotBlank())
        assertTrue(generator.text("id").isNotBlank())
        val about = set.getValue("about").jsonObject
        assertEquals("Alice", about.text("dc:title"))
        assertEquals("application/epub+zip", about.text("dc:format"))
        assertEquals("urn:isbn:1234567890", about.getValue("dc:identifier").jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun `the generator points at where the app is published`() {
        val generator = written(noted).getValue("generator").jsonObject

        assertEquals("https://github.com/sbkong/simple-book-reader", generator.text("id"))
    }

    @Test
    fun `a book with no identifier is still described`() {
        val json = encodeAnnotationSet(SharedBook("Alice", null), listOf(plain), SetStamp("s", 0))

        assertFalse(Json.parseToJsonElement(json).jsonObject.getValue("about").jsonObject.containsKey("dc:identifier"))
    }

    @Test
    fun `a highlight is written the way other readers expect`() {
        val item = written(noted).getValue("items").jsonArray.single().jsonObject

        assertEquals("http://www.w3.org/ns/anno.jsonld", item.text("@context"))
        assertEquals("urn:uuid:0b0e4b3a-0000-4000-8000-000000000001", item.text("id"))
        assertEquals("Annotation", item.text("type"))
        assertEquals("2023-10-14T15:13:28Z", item.text("created"))
        val body = item.getValue("body").jsonObject
        assertEquals("TextualBody", body.text("type"))
        assertEquals("Who is late?", body.text("value"))
        assertEquals("green", body.text("color"))
        assertEquals("solid", body.text("highlight"))
        val target = item.getValue("target").jsonObject
        assertEquals("OEBPS/ch1.xhtml", target.text("source"))
        val heading = target.getValue("meta").jsonObject.getValue("headings").jsonArray.single().jsonObject
        assertEquals("Down the Rabbit-Hole", heading.text("txt"))
        val selectors = target.getValue("selector").jsonArray.map { it.jsonObject }
        val quote = selectors.single { it.text("type") == "TextQuoteSelector" }
        assertEquals("a \"white\" rabbit", quote.text("exact"))
        assertEquals("saw ", quote.text("prefix"))
        assertEquals(" run", quote.text("suffix"))
        assertEquals("0.25", selectors.single { it.text("type") == "ProgressionSelector" }.text("value"))
    }

    @Test
    fun `a highlight with no note, chapter or progression leaves those parts out`() {
        val item = written(plain).getValue("items").jsonArray.single().jsonObject
        val target = item.getValue("target").jsonObject

        assertEquals("", item.getValue("body").jsonObject.text("value"), "the body stays: it carries the colour")
        assertFalse(target.containsKey("meta"))
        val selectors = target.getValue("selector").jsonArray.map { it.jsonObject.text("type") }
        assertEquals(listOf("TextQuoteSelector"), selectors)
    }

    @Test
    fun `what was written is read back the same`() {
        val json = encodeAnnotationSet(book, listOf(noted, plain), SetStamp("set-1", 0))

        assertEquals(listOf(noted, plain), decodeAnnotationSet(json))
    }

    @Test
    fun `a set made by another reader is understood`() {
        val fromAnotherReader = """
            {"@context":"http://www.w3.org/ns/anno.jsonld","id":"urn:uuid:123","type":"AnnotationSet",
             "generator":"https://example.org/reader","about":{},
             "items":[
              {"id":"urn:uuid:aaa","type":"Annotation","created":"2024-01-29T09:00:00Z",
               "target":{"source":"text/ch1.html","selector":[
                 {"type":"ProgressionSelector","value":0.5},
                 {"type":"TextQuoteSelector","exact":"hello"}]},
               "body":{"type":"TextualBody","value":"j'adore !","color":"teal"}},
              {"id":"bbb","type":"Annotation","created":"not a date",
               "target":{"source":"text/ch2.html","selector":[{"type":"TextQuoteSelector","exact":"bye","prefix":"good","suffix":"!"}]}},
              {"id":"urn:uuid:ccc","type":"Annotation","created":"2024-01-29T09:00:00Z",
               "target":{"source":"text/ch3.html","selector":[{"type":"ProgressionSelector","value":0.1}]}},
              {"id":"urn:uuid:ddd","type":"Annotation","target":{"selector":[{"type":"TextQuoteSelector","exact":"x"}]}},
              "not an annotation"
             ]}
        """.trimIndent()

        val read = decodeAnnotationSet(fromAnotherReader)

        assertEquals(
            listOf(
                SharedHighlight(
                    "aaa",
                    SharedPassage("text/ch1.html", "hello", "", "", 0.5f),
                    HighlightColor.YELLOW,
                    "j'adore !",
                    null,
                    1_706_518_800_000,
                ),
                SharedHighlight(
                    "bbb",
                    SharedPassage("text/ch2.html", "bye", "good", "!", null),
                    HighlightColor.YELLOW,
                    null,
                    null,
                    0,
                ),
            ),
            read,
            "only annotations that quote text in a named file can be shown; a bookmark or a damaged one is skipped",
        )
    }

    @Test
    fun `a file that is not an annotation set is refused`() {
        assertNull(decodeAnnotationSet("this is not JSON"))
        assertNull(decodeAnnotationSet("[1, 2]"))
        assertNull(decodeAnnotationSet("""{"type":"Annotation","items":[]}"""))
        assertNull(decodeAnnotationSet("""{"type":"AnnotationSet"}"""))
        assertNull(decodeAnnotationSet("""{"type":"AnnotationSet","items":{}}"""))
        assertEquals(emptyList<SharedHighlight>(), decodeAnnotationSet("""{"type":"AnnotationSet","items":[]}"""))
    }
}
