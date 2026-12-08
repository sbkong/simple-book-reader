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
        val renamingStudy = NamePlace(renaming = study.id)
        assertEquals(FolderName.Usable("STUDY"), folderName("STUDY", listOf(study, novels), renamingStudy))
        assertEquals(FolderName.Taken, folderName("Novels", listOf(study, novels), renamingStudy))
    }

    private val maths = Folder(FolderId("f3"), "Maths", 3L, parent = study.id)
    private val algebra = Folder(FolderId("f4"), "Algebra", 4L, parent = maths.id)
    private val history = Folder(FolderId("f5"), "History", 5L, parent = study.id)

    @Test
    fun `folders inside folders are listed under the folder they are in, oldest first at every level`() {
        val nested = Shelving(listOf(novels, algebra, history, study, maths))

        val tree = nested.tree()

        assertEquals(listOf("Study", "Maths", "Algebra", "History", "Novels"), tree.map { it.folder.name })
        assertEquals(listOf(0, 1, 2, 1, 0), tree.map { it.depth })
        assertEquals(listOf("Study", "Maths", "Algebra"), tree[2].path)
        assertEquals(listOf("Novels"), tree.last().path)
    }

    @Test
    fun `a folder whose parent is gone is shown at the top and nothing is listed twice`() {
        val orphaned = Shelving(listOf(study, algebra))

        assertEquals(listOf("Study" to 0, "Algebra" to 0), orphaned.tree().map { it.folder.name to it.depth })
        assertEquals(emptyList<FolderInTree>(), Shelving().tree())
    }

    @Test
    fun `two folders may share a name only when they are inside different folders`() {
        val existing = listOf(study, novels, maths)

        assertEquals(FolderName.Usable("Maths"), folderName("Maths", existing), "the top has no Maths")
        assertEquals(FolderName.Taken, folderName("maths", existing, NamePlace(parent = study.id)))
        assertEquals(FolderName.Usable("Maths"), folderName("Maths", existing, NamePlace(parent = novels.id)))
        val renamingMaths = NamePlace(study.id, renaming = maths.id)
        assertEquals(FolderName.Usable("Maths"), folderName("Maths", existing, renamingMaths))
        assertEquals(FolderName.Taken, folderName("Study", existing), "Study is taken at the top")
    }

    private val all = Shelving(listOf(study, novels, maths, algebra, history))

    @Test
    fun `a folder is put inside another, or back at the top, and keeps everything else about it`() {
        assertEquals(FolderMove.Allowed(novels.copy(parent = maths.id)), all.moveFolder(novels, into = maths.id))
        assertEquals(FolderMove.Allowed(algebra.copy(parent = null)), all.moveFolder(algebra, into = null))
        assertEquals(FolderMove.Allowed(maths), all.moveFolder(maths, into = study.id), "staying where it is")
    }

    @Test
    fun `a folder cannot go inside itself or inside a folder that is inside it`() {
        assertEquals(FolderMove.IntoItself, all.moveFolder(study, into = study.id))
        assertEquals(FolderMove.IntoItself, all.moveFolder(study, into = maths.id))
        assertEquals(FolderMove.IntoItself, all.moveFolder(study, into = algebra.id))
        assertEquals(setOf(study.id, maths.id, algebra.id, history.id), all.withEverythingInside(study.id))
        assertEquals(setOf(novels.id), all.withEverythingInside(novels.id))
    }

    @Test
    fun `a folder cannot go where a folder of the same name already is`() {
        val otherMaths = Folder(FolderId("f9"), "MATHS", 9L)
        val crowded = Shelving(all.folders + otherMaths)

        assertEquals(FolderMove.NameTaken, crowded.moveFolder(otherMaths, into = study.id))
        assertEquals(FolderMove.NameTaken, crowded.moveFolder(maths, into = null))
        assertEquals(FolderMove.Allowed(otherMaths.copy(parent = novels.id)), crowded.moveFolder(otherMaths, novels.id))
    }

    @Test
    fun `the places offered for a folder leave out the folder and everything inside it`() {
        assertEquals(listOf("Novels"), all.placesFor(study).map { it.folder.name })
        // Algebra is inside Maths, so it is not a place Maths can go.
        assertEquals(listOf("Study", "History", "Novels"), all.placesFor(maths).map { it.folder.name })
        assertEquals(listOf("Study", "Maths", "Algebra", "History"), all.placesFor(novels).map { it.folder.name })
    }

    @Test
    fun `a folder inside another shows only the books put in it`() {
        val nested = Shelving(listOf(study, maths), mapOf(a.id to study.id, b.id to maths.id))

        assertEquals(listOf(a), nested.booksOn(Shelf.InFolder(study.id), listOf(a, b, c)))
        assertEquals(listOf(b), nested.booksOn(Shelf.InFolder(maths.id), listOf(a, b, c)))
        assertEquals(1, nested.countIn(study.id, listOf(a, b, c)))
    }

    @Test
    fun `a folder and its id are never blank`() {
        assertThrows(IllegalArgumentException::class.java) { Folder(FolderId("f"), "  ", 1L) }
        assertThrows(IllegalArgumentException::class.java) { FolderId(" ") }
    }
}
