package com.irochi.simplebookreader.app.settings

/**
 * The words of the app's own sample book, the opening chapter of The Nine Cloud Dream retold in
 * the app's language: what its cover says, what the chapter is called, and the chapter itself.
 */
internal class SampleWords(
    val title: String,
    val author: String,
    val note: String,
    val chapter: String,
    val passages: List<String>,
)

/**
 * The sample book read from its text: the first three lines are the cover's, the line that begins
 * with a hash is the chapter's name, and every line after it is a passage. Empty lines only part
 * the others. A text cut short still gives a book, with whatever is missing left empty.
 */
internal fun sampleWords(text: String): SampleWords {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val cover = lines.takeWhile { !it.startsWith(CHAPTER_MARK) }
    val chapter = lines.firstOrNull { it.startsWith(CHAPTER_MARK) }.orEmpty().removePrefix(CHAPTER_MARK).trim()
    val (title, author, note) = List(COVER_LINES) { cover.getOrElse(it) { "" } }
    return SampleWords(title, author, note, chapter, lines.drop(cover.size + 1))
}

private const val CHAPTER_MARK = "#"
private const val COVER_LINES = 3
