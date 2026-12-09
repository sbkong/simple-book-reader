package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SharedBookmarkTest {
    private val book = SharedBook("Alice", null)
    private val stamp = SetStamp("set-1", 0)
    private val marked = SharedBookmark("bm-1", "OEBPS/ch3.xhtml", 0.4f, "Chapter 3", 1_697_296_408_000)
    private val bare = SharedBookmark("bm-2", "OEBPS/ch1.xhtml", null, null, 5_000)
    private val highlight = SharedHighlight(
        "hl-1",
        SharedPassage("OEBPS/ch1.xhtml", "white rabbit", "a ", " ran", 0.25f),
        HighlightColor.YELLOW,
        null,
        null,
        6_000,
    )

    private fun items(json: String) = Json.parseToJsonElement(json).jsonObject.getValue("items").jsonArray

    @Test
    fun `a bookmark is written as an annotation that says it is one and quotes nothing`() {
        val item = items(encodeAnnotationSet(book, emptyList(), stamp, listOf(marked))).single().jsonObject

        assertEquals("urn:uuid:bm-1", item.getValue("id").jsonPrimitive.content)
        assertEquals("Annotation", item.getValue("type").jsonPrimitive.content)
        assertEquals("bookmarking", item.getValue("motivation").jsonPrimitive.content)
        assertEquals("2023-10-14T15:13:28Z", item.getValue("created").jsonPrimitive.content)
        assertFalse(item.containsKey("body"), "a bookmark has nothing written on it")
        val target = item.getValue("target").jsonObject
        assertEquals("OEBPS/ch3.xhtml", target.getValue("source").jsonPrimitive.content)
        val selector = target.getValue("selector").jsonArray.single().jsonObject
        assertEquals("ProgressionSelector", selector.getValue("type").jsonPrimitive.content)
        assertEquals("0.4", selector.getValue("value").jsonPrimitive.content)
        val heading = target.getValue("meta").jsonObject.getValue("headings").jsonArray.single().jsonObject
        assertEquals("Chapter 3", heading.getValue("txt").jsonPrimitive.content)
    }

    @Test
    fun `the words at a bookmark's place go out as a quote and it is still read back as a bookmark`() {
        val quoting = marked.copy(quote = "It was the best of times")
        val json = encodeAnnotationSet(book, emptyList(), stamp, listOf(quoting))

        val selectors = items(json).single().jsonObject.getValue("target").jsonObject.getValue("selector").jsonArray
        val quote = selectors.first().jsonObject
        assertEquals("TextQuoteSelector", quote.getValue("type").jsonPrimitive.content)
        assertEquals("It was the best of times", quote.getValue("exact").jsonPrimitive.content)
        assertEquals("ProgressionSelector", selectors.last().jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals(listOf(quoting), decodeBookmarks(json))
        assertEquals(emptyList<SharedHighlight>(), decodeAnnotationSet(json), "quoting does not make it a highlight")
    }

    @Test
    fun `a bookmark that knows only its file leaves the rest out`() {
        val target = items(encodeAnnotationSet(book, emptyList(), stamp, listOf(bare))).single().jsonObject
            .getValue("target").jsonObject

        assertFalse(target.containsKey("meta"))
        assertEquals(0, target.getValue("selector").jsonArray.size)
    }

    @Test
    fun `highlights and bookmarks travel in one file and each is read back as what it was`() {
        val json = encodeAnnotationSet(book, listOf(highlight), stamp, listOf(marked, bare))

        assertEquals(3, items(json).size)
        assertEquals(listOf(highlight), decodeAnnotationSet(json))
        assertEquals(listOf(marked, bare), decodeBookmarks(json))
    }

    @Test
    fun `a file with no bookmarks is written exactly as before`() {
        val before = encodeAnnotationSet(book, listOf(highlight), stamp)

        assertEquals(before, encodeAnnotationSet(book, listOf(highlight), stamp, emptyList()))
    }

    @Test
    fun `bookmarks made by another reader are understood`() {
        val fromAnotherReader = """
            {"type":"AnnotationSet","items":[
              {"id":"urn:uuid:says-so","type":"Annotation","created":"2024-01-29T09:00:00Z","motivation":"bookmarking",
               "body":{"type":"TextualBody","value":""},
               "target":{"source":"text/ch1.html","selector":[{"type":"ProgressionSelector","value":0.5}]}},
              {"id":"urn:uuid:no-body","type":"Annotation",
               "target":{"source":"text/ch2.html","selector":[{"type":"CssSelector","value":"#p3"}]}},
              {"id":"urn:uuid:a-comment","type":"Annotation","body":{"type":"TextualBody","value":"about the page"},
               "target":{"source":"text/ch3.html","selector":[{"type":"ProgressionSelector","value":0.1}]}},
              {"id":"urn:uuid:quoting","type":"Annotation","motivation":"bookmarking",
               "body":{"type":"TextualBody","value":"","highlight":"bookmark"},
               "target":{"source":"text/ch4.html","selector":[
                 {"type":"TextQuoteSelector","exact":"words","prefix":"","suffix":""},
                 {"type":"ProgressionSelector","value":0.75}]}},
              {"id":"urn:uuid:a-highlight","type":"Annotation","motivation":"highlighting",
               "target":{"source":"text/ch4.html","selector":[{"type":"TextQuoteSelector","exact":"words"}]}},
              {"id":"urn:uuid:nowhere","type":"Annotation","motivation":"bookmarking","target":{}},
              {"type":"Annotation","motivation":"bookmarking","target":{"source":"text/ch5.html"}}
            ]}
        """.trimIndent()

        assertEquals(
            listOf(
                SharedBookmark("says-so", "text/ch1.html", 0.5f, null, 1_706_518_800_000),
                SharedBookmark("no-body", "text/ch2.html", null, null, 0),
                SharedBookmark("quoting", "text/ch4.html", 0.75f, null, 0, quote = "words"),
            ),
            decodeBookmarks(fromAnotherReader),
            "a note about a page, marked text, and bookmarks with no file or no id are not bookmarks",
        )
        assertEquals(listOf("a-highlight"), decodeAnnotationSet(fromAnotherReader)?.map { it.id })
    }

    @Test
    fun `a file that is not an annotation set has no bookmarks to give`() {
        assertNull(decodeBookmarks("not JSON"))
        assertNull(decodeBookmarks("""{"type":"Annotation","items":[]}"""))
        assertEquals(emptyList<SharedBookmark>(), decodeBookmarks("""{"type":"AnnotationSet","items":["text", 3]}"""))
    }
}
