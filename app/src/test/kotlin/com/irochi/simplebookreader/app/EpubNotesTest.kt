package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.EMBEDDED_ANNOTATIONS
import com.irochi.simplebookreader.app.epub.EpubNotes
import com.irochi.simplebookreader.app.epub.NotesExport
import com.irochi.simplebookreader.app.epub.NotesPlaces
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.app.epub.NotesResult
import com.irochi.simplebookreader.app.epub.NotesShelf
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkFrame
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.SetStamp
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.decodeAnnotationSet
import com.irochi.simplebookreader.domain.annotation.decodeBookmarks
import com.irochi.simplebookreader.domain.annotation.decodeStrokes
import com.irochi.simplebookreader.domain.annotation.encodeAnnotationSet
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubLocation
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class EpubNotesTest {
    @TempDir
    lateinit var folder: File

    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val outside = FakeOutsideFiles()
    private val kept = InMemoryEpubHighlights()
    private val marks = InMemoryBookmarks()
    private val drawn = InMemoryTiedStrokes()

    /** A stroke tied to a letter in [file] of the book. */
    private fun stroke(id: String, file: String): TiedStroke {
        val line = Stroke(listOf(PagePoint(0f, 0f), PagePoint(1f, 0.5f)), InkColor(-16777216), 0.05f, PenKind.PEN)
        return TiedStroke(id, EpubLocation("{\"href\":\"$file\"}", 0.3f), InkFrame(1f, 2f, 3f), line, null, 7L)
    }
    private val first = marked("a", "c1.xhtml", 0.1f, "early words").copy(note = "a note", chapter = "One")
    private val second = marked("b", "c2.xhtml", 0.8f, "later words").copy(chapter = "Two")
    private val lost = marked("c", "gone.xhtml", 0.9f, "words in a lost file")
    private val shelf = NotesShelf(book, listOf(first, second, lost), FakeSharing())
    private val results = mutableListOf<NotesResult>()

    private fun marked(id: String, file: String, progress: Float, words: String) =
        EpubHighlight(id, EpubLocation(file, progress), words, HighlightColor.PINK, null, null, 5L)

    private fun received(id: String, file: String, words: String, note: String?) =
        SharedHighlight(id, SharedPassage(file, words, "", "", 0.5f), HighlightColor.GREEN, note, null, 9L)

    private fun notes(files: BookFiles = InMemoryBookFiles(), outside: FakeOutsideFiles = this.outside) = EpubNotes(
        places = NotesPlaces(outside, files, kept, marks, drawn),
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        stamp = { SetStamp("set", 1_000L) },
    )

    private fun export(kind: NotesExport, notes: EpubNotes = notes()): String {
        notes.answered(NotesRequest.Export(kind, shelf), "content://chosen") { results += it }
        return outside.written["content://chosen"]?.toString(Charsets.UTF_8).orEmpty()
    }

    private fun sampleEpub(vararg extra: Pair<String, String>): File {
        val file = File(folder, "e1.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            val mimetype = "application/epub+zip".toByteArray()
            val stored = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetype.size.toLong()
                compressedSize = mimetype.size.toLong()
                crc = CRC32().apply { update(mimetype) }.value
            }
            zip.putNextEntry(stored)
            zip.write(mimetype)
            zip.closeEntry()
            (listOf("OEBPS/c1.xhtml" to "<p>chapter one</p>") + extra).forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    private fun filesKeeping(epub: File) = object : BookFiles by InMemoryBookFiles() {
        override fun locate(id: BookId, format: BookFormat) = StoredBookFile(epub.path)
    }

    private fun entriesOf(zip: ByteArray): List<Triple<String, Int, String>> {
        val entries = mutableListOf<Triple<String, Int, String>>()
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                entries += Triple(entry.name, entry.method, input.readBytes().toString(Charsets.UTF_8))
                entry = input.nextEntry
            }
        }
        return entries
    }

    @Test
    fun `the annotation file holds every highlight that still has a place, under the book's own title`() {
        val written = export(NotesExport.ANNOTATION_FILE)

        assertEquals(listOf<NotesResult>(NotesResult.Exported(true)), results)
        assertEquals(listOf("a", "b"), decodeAnnotationSet(written)?.map { it.id })
        val titled = written.contains("\"dc:title\":\"A Novel\"")
        assertTrue(titled, "a book with no title of its own is named as in the library")
        assertTrue(written.contains("urn:uuid:set"), written)
        assertEquals("A Novel.annotation", NotesRequest.Export(NotesExport.ANNOTATION_FILE, shelf).fileName)
    }

    @Test
    fun `a book's own title is used when it has one`() {
        val titled = NotesShelf(book, listOf(first), FakeSharing(title = "The Real Title"))

        notes().answered(NotesRequest.Export(NotesExport.ANNOTATION_FILE, titled), "content://chosen") { results += it }

        val written = outside.written.getValue("content://chosen").toString(Charsets.UTF_8)
        assertTrue(written.contains("\"dc:title\":\"The Real Title\""), written)
    }

    @Test
    fun `the notes go out as a web page or as markdown`() {
        val page = export(NotesExport.WEB_PAGE)
        assertTrue(page.startsWith("<!DOCTYPE html>"), page)
        assertTrue(page.contains("<blockquote>early words</blockquote>"), page)

        val markdown = export(NotesExport.MARKDOWN)
        assertTrue(markdown.startsWith("# A Novel\n"), markdown)
        assertTrue(markdown.contains("> later words"), markdown)
        assertEquals("A Novel.md", NotesRequest.Export(NotesExport.MARKDOWN, shelf).fileName)
    }

    @Test
    fun `a copy of the book carries the annotation file inside and is otherwise the same book`() {
        val epub = sampleEpub()
        val before = epub.readBytes()

        notes(filesKeeping(epub)).answered(NotesRequest.Export(NotesExport.EPUB_WITH_NOTES, shelf), "content://copy") {
            results += it
        }

        assertEquals(listOf<NotesResult>(NotesResult.Exported(true)), results)
        val entries = entriesOf(outside.written.getValue("content://copy"))
        assertEquals(listOf("mimetype", "OEBPS/c1.xhtml", EMBEDDED_ANNOTATIONS), entries.map { it.first })
        assertEquals(ZipEntry.STORED, entries.first().second, "the first entry must stay uncompressed")
        assertEquals("application/epub+zip", entries.first().third)
        assertEquals("<p>chapter one</p>", entries[1].third)
        assertEquals(listOf("a", "b"), decodeAnnotationSet(entries.last().third)?.map { it.id })
        assertArrayEquals(before, epub.readBytes(), "the library's copy is not touched")
    }

    @Test
    fun `annotations already inside the book are replaced, not doubled`() {
        val epub = sampleEpub(EMBEDDED_ANNOTATIONS to "old annotations")

        notes(filesKeeping(epub)).answered(NotesRequest.Export(NotesExport.EPUB_WITH_NOTES, shelf), "content://copy") {}

        val inside = entriesOf(outside.written.getValue("content://copy")).filter { it.first == EMBEDDED_ANNOTATIONS }
        assertEquals(1, inside.size)
        assertEquals(listOf("a", "b"), decodeAnnotationSet(inside.single().third)?.map { it.id })
    }

    @Test
    fun `an export that cannot be written, or of a book whose file is gone, is reported`() {
        val nowhere = FakeOutsideFiles(writable = false)
        val asMarkdown = NotesRequest.Export(NotesExport.MARKDOWN, shelf)
        notes(outside = nowhere).answered(asMarkdown, "content://x") { results += it }
        notes().answered(NotesRequest.Export(NotesExport.EPUB_WITH_NOTES, shelf), "content://y") { results += it }

        assertEquals(listOf<NotesResult>(NotesResult.Exported(false), NotesResult.Exported(false)), results)
        assertTrue(outside.written.isEmpty())
    }

    @Test
    fun `highlights made elsewhere are added when they belong to this book`() {
        val fromElsewhere = listOf(
            received("x", "c2.xhtml", "their words", "theirs"),
            received("y", "another-book.xhtml", "other", null),
        )
        val file = encodeAnnotationSet(SharedBook("A Novel", null), fromElsewhere, SetStamp("s", 0))
        outside.texts["content://picked"] = file

        notes().answered(NotesRequest.Import(shelf), "content://picked") { results += it }

        assertEquals(listOf<NotesResult>(NotesResult.Imported(1)), results)
        val added = kept.kept(book.id).single()
        assertEquals("their words", added.text)
        assertEquals("theirs", added.note)
        assertEquals(HighlightColor.GREEN, added.color)
    }

    private fun bookmarkAt(file: String, progress: Float, at: Long = 3L) =
        Bookmark(book.id, BookmarkPlace.Epub(EpubLocation(file, progress)), at)

    @Test
    fun `the annotation file carries the book's bookmarks beside its highlights`() {
        val marked = NotesShelf(
            book,
            listOf(first),
            FakeSharing(),
            listOf(bookmarkAt("c2.xhtml", 0.3f), bookmarkAt("gone.xhtml", 0.9f)),
        )

        notes().answered(NotesRequest.Export(NotesExport.ANNOTATION_FILE, marked), "content://chosen") { results += it }

        val written = outside.written.getValue("content://chosen").toString(Charsets.UTF_8)
        assertEquals(listOf("a"), decodeAnnotationSet(written)?.map { it.id })
        val bookmark = checkNotNull(decodeBookmarks(written)).single()
        assertEquals("c2.xhtml", bookmark.source)
        assertEquals(0.3f, bookmark.progression)
        assertEquals(3L, bookmark.createdAt)
    }

    @Test
    fun `bookmarks made elsewhere are added, but not where the book already has one`() = runTest {
        marks.add(bookmarkAt("c1.xhtml", 0.5f))
        val fromElsewhere = listOf(
            SharedBookmark("new", "c2.xhtml", 0.25f, null, 9L),
            SharedBookmark("same-place", "c1.xhtml", 0.5f, null, 9L),
            SharedBookmark("twice-in-the-file", "c2.xhtml", 0.25f, null, 10L),
            SharedBookmark("other-book", "another-book.xhtml", 0.1f, null, 9L),
        )
        val highlights = listOf(received("x", "c2.xhtml", "words", null))
        val file = encodeAnnotationSet(SharedBook("A Novel", null), highlights, SetStamp("s", 0), fromElsewhere)
        outside.texts["content://picked"] = file

        notes().answered(NotesRequest.Import(shelf), "content://picked") { results += it }

        assertEquals(listOf<NotesResult>(NotesResult.Imported(2)), results, "one highlight and one new bookmark")
        val places = marks.of(book.id).first().map { (it.place as BookmarkPlace.Epub).location }
        assertEquals(listOf(EpubLocation("c2.xhtml", 0.25f), EpubLocation("c1.xhtml", 0.5f)), places)
    }

    @Test
    fun `a file that is not an annotation file, or cannot be read, adds nothing`() {
        outside.texts["content://picked"] = "just some text"

        notes().answered(NotesRequest.Import(shelf), "content://picked") { results += it }
        notes().answered(NotesRequest.Import(shelf), "content://missing") { results += it }

        assertEquals(listOf<NotesResult>(NotesResult.Imported(null), NotesResult.Imported(null)), results)
        assertTrue(kept.kept(book.id).isEmpty())
    }

    @Test
    fun `nothing happens when the reader backs out of choosing a place or nothing was asked for`() {
        notes().answered(NotesRequest.Export(NotesExport.MARKDOWN, shelf), place = null) { results += it }
        notes().answered(null, place = "content://chosen") { results += it }

        assertTrue(results.isEmpty())
        assertTrue(outside.written.isEmpty())
    }

    @Test
    fun `what was drawn by hand goes into the annotation file and into the copy of the book, where it has a place`() {
        val strokes = listOf(stroke("s1", "c1.xhtml"), stroke("s2", "gone.xhtml"))
        val inked = NotesShelf(book, listOf(first), FakeSharing(), strokes = strokes)

        notes().answered(NotesRequest.Export(NotesExport.ANNOTATION_FILE, inked), "content://chosen") { results += it }

        val written = outside.written.getValue("content://chosen").toString(Charsets.UTF_8)
        assertEquals(listOf(stroke("s1", "c1.xhtml")), decodeStrokes(written))
        assertEquals(listOf("a"), decodeAnnotationSet(written)?.map { it.id })
    }

    @Test
    fun `strokes a file carries are kept for the book as they were drawn, those it has a file for and has not got`() {
        val sent = listOf(stroke("s1", "c1.xhtml"), stroke("s2", "gone.xhtml"), stroke("s3", "c2.xhtml"))
        val about = SharedBook("A Novel", null)
        outside.texts["content://picked"] = encodeAnnotationSet(about, emptyList(), SetStamp("x", 1), strokes = sent)
        val has = NotesShelf(book, emptyList(), FakeSharing(), strokes = listOf(stroke("s3", "c2.xhtml")))

        notes().answered(NotesRequest.Import(has), "content://picked") { results += it }

        assertEquals(listOf<NotesResult>(NotesResult.Imported(1)), results)
        assertEquals(listOf(stroke("s1", "c1.xhtml")), drawn.kept.value)
    }
}
