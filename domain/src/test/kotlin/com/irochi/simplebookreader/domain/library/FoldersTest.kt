package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FoldersTest {
    private fun book(id: String) = Book(BookId(id), "Book $id", BookFormat.PDF, PageCount(1), 1L)

    private val a = book("a")
    private val b = book("b")
    private val c = book("c")
    private val study = Folder(FolderId("f1"), "Study", 1L)
    private val novels = Folder(FolderId("f2"), "Novels", 2L)
    private val shelving = Shelving(listOf(study, novels), mapOf(a.id to study.id, c.id to study.id))

    @Test
    fun `every book is on the shelf that shows everything, whatever folder it is in`() {
        assertEquals(listOf(a, b, c), shelving.booksOn(Shelf.Everything, listOf(a, b, c)))
    }

    @Test
    fun `a folder's shelf shows the books in it, in the library's order`() {
        assertEquals(listOf(a, c), shelving.booksOn(Shelf.InFolder(study.id), listOf(a, b, c)))
        assertEquals(emptyList<Book>(), shelving.booksOn(Shelf.InFolder(novels.id), listOf(a, b, c)))
    }

    @Test
    fun `the shelf of a folder that is gone shows everything`() {
        val gone = Shelf.InFolder(FolderId("deleted"))

        assertEquals(Shelf.Everything, shelving.showing(gone))
        assertEquals(listOf(a, b, c), shelving.booksOn(gone, listOf(a, b, c)))
        assertEquals(Shelf.InFolder(study.id), shelving.showing(Shelf.InFolder(study.id)))
        assertEquals(Shelf.Everything, shelving.showing(Shelf.Everything))
    }

    @Test
    fun `a shelf knows its folder and a folder how many books it holds`() {
        assertEquals(study, shelving.folderOn(Shelf.InFolder(study.id)))
        assertNull(shelving.folderOn(Shelf.Everything))
        assertNull(shelving.folderOn(Shelf.InFolder(FolderId("deleted"))))
        assertEquals(2, shelving.countIn(study.id, listOf(a, b, c)))
        assertEquals(1, shelving.countIn(study.id, listOf(a, b)), "a book no longer in the library is not counted")
        assertEquals(0, shelving.countIn(novels.id, listOf(a, b, c)))
    }

    @Test
    fun `a folder name is kept without the spaces around it`() {
        assertEquals(FolderName.Usable("To read"), folderName("  To read ", listOf(study, novels)))
    }

    @Test
    fun `a folder needs a name and two folders cannot share one`() {
        assertEquals(FolderName.Blank, folderName("   ", listOf(study)))
        assertEquals(FolderName.Taken, folderName("study", listOf(study, novels)))
        assertEquals(FolderName.Taken, folderName(" Novels ", listOf(study, novels)))
    }

    @Test
    fun `a folder being renamed may keep its own name but not take another's`() {
        assertEquals(FolderName.Usable("STUDY"), folderName("STUDY", listOf(study, novels), renaming = study.id))
        assertEquals(FolderName.Taken, folderName("Novels", listOf(study, novels), renaming = study.id))
    }

    @Test
    fun `a folder and its id are never blank`() {
        assertThrows(IllegalArgumentException::class.java) { Folder(FolderId("f"), "  ", 1L) }
        assertThrows(IllegalArgumentException::class.java) { FolderId(" ") }
    }
}
