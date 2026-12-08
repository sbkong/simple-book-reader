package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.flow.Flow

/** The highlight colours shared with other EPUB readers. [standardName] is the name they use. */
enum class HighlightColor(val standardName: String) {
    PINK("pink"),
    ORANGE("orange"),
    YELLOW("yellow"),
    GREEN("green"),
    BLUE("blue"),
    PURPLE("purple"),
    ;

    companion object {
        /** A colour another reader did not name, or named differently, becomes yellow, as other readers do. */
        fun ofStandardName(name: String?): HighlightColor = entries.firstOrNull { it.standardName == name } ?: YELLOW
    }
}

/**
 * Text the reader marked in an EPUB, with an optional note. An EPUB cannot hold these inside itself
 * in a way other readers see, so they are kept by the app and exchanged as separate files.
 * [chapter] is the title of the chapter it is in, when the book gives one.
 */
data class EpubHighlight(
    val id: String,
    val location: EpubLocation,
    val text: String,
    val color: HighlightColor,
    val note: String?,
    val chapter: String?,
    val createdAt: Long,
) {
    init {
        require(id.isNotBlank()) { "A highlight needs an id" }
        require(text.isNotBlank()) { "A highlight marks some text" }
    }
}

/**
 * Words the reader selected in an EPUB and asked to mark. [wantsNote] is true when they asked to
 * write a note about them rather than only highlight them.
 */
data class MarkedText(val location: EpubLocation, val text: String, val chapter: String?, val wantsNote: Boolean) {
    /** The highlight these words become. */
    fun highlighted(id: String, color: HighlightColor, now: Long) =
        EpubHighlight(id, location, text, color, note = null, chapter = chapter, createdAt = now)
}

/** Remembers each EPUB's highlights. */
interface EpubHighlights {
    /** The book's highlights from front to back, and every later change. */
    fun of(book: BookId): Flow<List<EpubHighlight>>

    /** Adds the highlight, or replaces the one with the same id. */
    suspend fun add(book: BookId, highlight: EpubHighlight)

    suspend fun remove(book: BookId, id: String)
}

/** Everything marked in a book, gathered by chapter in the book's order, as a Markdown document. */
fun notesAsMarkdown(title: String, highlights: List<EpubHighlight>): String = buildString {
    append("# ").append(title).append('\n')
    byChapter(highlights).forEach { (chapter, marked) ->
        if (chapter != null) append("\n## ").append(chapter).append('\n')
        marked.forEach { highlight ->
            append("\n> ").append(highlight.text.trim().replace("\n", "\n> ")).append('\n')
            if (highlight.note != null) append('\n').append(highlight.note).append('\n')
        }
    }
}

/** The same as [notesAsMarkdown], as a web page any browser can show. */
fun notesAsHtml(title: String, highlights: List<EpubHighlight>): String = buildString {
    append("<!DOCTYPE html>\n<html><head><meta charset=\"utf-8\">")
    append("<title>").append(escaped(title)).append("</title></head>\n")
    append("<body>\n<h1>").append(escaped(title)).append("</h1>\n")
    byChapter(highlights).forEach { (chapter, marked) ->
        if (chapter != null) append("<h2>").append(escaped(chapter)).append("</h2>\n")
        marked.forEach { highlight ->
            append("<blockquote>").append(escaped(highlight.text.trim())).append("</blockquote>\n")
            if (highlight.note != null) append("<p>").append(escaped(highlight.note)).append("</p>\n")
        }
    }
    append("</body></html>\n")
}

/**
 * Highlights in the book's order, split wherever the chapter changes. Words with no chapter stay
 * under the heading before them rather than starting a nameless section.
 */
private fun byChapter(highlights: List<EpubHighlight>): List<Pair<String?, List<EpubHighlight>>> {
    val sections = mutableListOf<Pair<String?, MutableList<EpubHighlight>>>()
    highlights.sortedBy { it.location.progress }.forEach { highlight ->
        val current = sections.lastOrNull()
        if (current == null || (highlight.chapter != null && highlight.chapter != current.first)) {
            sections += highlight.chapter to mutableListOf(highlight)
        } else {
            current.second += highlight
        }
    }
    return sections
}

/** What was marked comes from a book and is shown as text, never as markup. */
private fun escaped(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
