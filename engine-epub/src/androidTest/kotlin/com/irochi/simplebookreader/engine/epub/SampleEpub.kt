package com.irochi.simplebookreader.engine.epub

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Small EPUB 3 books written from scratch into the app's private storage. */
object SampleEpub {
    const val TITLE = "A Sample Book"
    const val COVER_WIDTH = 200
    const val COVER_HEIGHT = 300

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** A book with [chapters] chapters of a few paragraphs each and, optionally, a solid red cover image. */
    fun withChapters(chapters: Int, cover: Boolean = true, name: String = "sample-$chapters-$cover.epub"): File =
        written(name, chapters, cover, encrypted = null)

    /** A book whose first chapter is marked as encrypted, the way a seller's lock (DRM) marks the text. */
    fun lockedBySeller(): File = written("locked.epub", chapters = 2, cover = true, encrypted = encryption(TEXT_LOCK, "chapter1.xhtml"))

    /** A book where only a picture is marked as scrambled, the way embedded fonts ordinarily are. */
    fun withScrambledExtras(): File = written("scrambled.epub", chapters = 2, cover = true, encrypted = encryption(FONT_SCRAMBLING, "cover.png"))

    private fun written(name: String, chapters: Int, cover: Boolean, encrypted: String?): File {
        val file = File(context.filesDir, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.stored("mimetype", "application/epub+zip".toByteArray())
            zip.deflated("META-INF/container.xml", CONTAINER)
            if (encrypted != null) zip.deflated("META-INF/encryption.xml", encrypted)
            zip.deflated("OEBPS/content.opf", packageDocument(chapters, cover))
            zip.deflated("OEBPS/nav.xhtml", navigation(chapters))
            repeat(chapters) { index -> zip.deflated("OEBPS/chapter${index + 1}.xhtml", chapter(index + 1)) }
            if (cover) zip.stored("OEBPS/cover.png", redPicture())
        }
        return file
    }

    fun garbage(): File = File(context.filesDir, "garbage.epub").apply { writeText("this is not an epub") }

    private fun ZipOutputStream.deflated(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray())
        closeEntry()
    }

    /** The mimetype entry of an EPUB must be stored uncompressed, which needs its size and checksum up front. */
    private fun ZipOutputStream.stored(name: String, bytes: ByteArray) {
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            crc = CRC32().apply { update(bytes) }.value
        }
        putNextEntry(entry)
        write(bytes)
        closeEntry()
    }

    private fun redPicture(): ByteArray {
        val bitmap = Bitmap.createBitmap(COVER_WIDTH, COVER_HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, FULL_QUALITY, it) }.toByteArray()
    }

    private fun packageDocument(chapters: Int, cover: Boolean): String {
        val items = (1..chapters).joinToString("\n") {
            """<item id="c$it" href="chapter$it.xhtml" media-type="application/xhtml+xml"/>"""
        }
        val spine = (1..chapters).joinToString("\n") { """<itemref idref="c$it"/>""" }
        val coverItem = if (cover) {
            """<item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/>"""
        } else {
            ""
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="id">urn:uuid:11111111-2222-3333-4444-555555555555</dc:identifier>
    <dc:title>$TITLE</dc:title>
    <dc:language>en</dc:language>
    <meta property="dcterms:modified">2026-01-01T00:00:00Z</meta>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    $coverItem
    $items
  </manifest>
  <spine>
    $spine
  </spine>
</package>"""
    }

    private fun navigation(chapters: Int): String {
        val entries = (1..chapters).joinToString("\n") { """<li><a href="chapter$it.xhtml">Chapter $it</a></li>""" }
        return """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>Contents</title></head>
<body><nav epub:type="toc"><ol>
$entries
</ol></nav></body></html>"""
    }

    private fun chapter(number: Int): String {
        val paragraphs = (1..PARAGRAPHS).joinToString("\n") {
            "<p>Chapter $number, paragraph $it. " + "The quick brown fox jumps over the lazy dog. ".repeat(SENTENCES) + "</p>"
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>Chapter $number</title></head>
<body><h1>Chapter $number</h1>
$paragraphs
</body></html>"""
    }

    private const val CONTAINER = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"""
    private fun encryption(algorithm: String, resource: String) = """<?xml version="1.0" encoding="UTF-8"?>
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData>
    <enc:EncryptionMethod Algorithm="$algorithm"/>
    <enc:CipherData><enc:CipherReference URI="OEBPS/$resource"/></enc:CipherData>
  </enc:EncryptedData>
</encryption>"""

    private const val TEXT_LOCK = "http://www.w3.org/2001/04/xmlenc#aes256-cbc"
    private const val FONT_SCRAMBLING = "http://www.idpf.org/2008/embedding"
    private const val PARAGRAPHS = 12
    private const val SENTENCES = 6
    private const val FULL_QUALITY = 100
}
