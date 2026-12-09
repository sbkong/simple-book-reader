package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.library.FolderStamp
import com.irochi.simplebookreader.app.library.Shelves
import com.irochi.simplebookreader.app.library.ShelvesState
import com.irochi.simplebookreader.app.library.moveProblemOf
import com.irochi.simplebookreader.app.library.problemOf
import com.irochi.simplebookreader.app.library.shelfChoices
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.FolderMove
import com.irochi.simplebookreader.domain.library.FolderName
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.ShelfMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShelvesTest {
    private val folders = InMemoryFolders()
    private var made = 0
    private val shelves = Shelves(
        CoroutineScope(UnconfinedTestDispatcher()),
        folders,
        FolderStamp(newId = { "f${++made}" }, now = { made.toLong() }),
    )
    private val a = Book(BookId("a"), "A", BookFormat.PDF, PageCount(1), 2L)
    private val b = Book(BookId("b"), "B", BookFormat.PDF, PageCount(1), 1L)

    private fun state(): ShelvesState = shelves.state.value

    private fun folder(name: String): Folder = state().shelving.folders.first { it.name == name }

    @Test
    fun `at first there are no folders and every book is shown`() {
        assertEquals(ShelvesState(), state())
        assertEquals(Shelf.Everything, state().shown)
        assertNull(state().folder)
    }

    /** Remembers one shelf, as storage does. */
    private class Memory(var kept: Shelf = Shelf.Everything) : ShelfMemory {
        override suspend fun remembered(): Shelf = kept

        override suspend fun remember(shelf: Shelf) {
            kept = shelf
        }
    }

    private fun shelvesWith(memory: ShelfMemory) =
        Shelves(CoroutineScope(UnconfinedTestDispatcher()), folders, FolderStamp(), memory)

    @Test
    fun `the shelf looked at is remembered and the library opens on it the next time`() {
        shelves.create("Study")
        val memory = Memory()

        shelvesWith(memory).show(Shelf.InFolder(FolderId("f1")))

        assertEquals(Shelf.InFolder(FolderId("f1")), memory.kept)
        assertEquals(folder("Study"), shelvesWith(memory).state.value.folder)
    }

    @Test
    fun `going back to every book is remembered too`() {
        val memory = Memory(Shelf.InFolder(FolderId("f1")))

        shelvesWith(memory).show(Shelf.Everything)

        assertEquals(Shelf.Everything, memory.kept)
    }

    @Test
    fun `a remembered folder that is gone shows every book`() {
        val opened = shelvesWith(Memory(Shelf.InFolder(FolderId("gone")))).state.value

        assertEquals(Shelf.Everything, opened.shown)
        assertNull(opened.folder)
    }

    @Test
    fun `a folder is made under the name typed and can be looked into`() {
        assertEquals(FolderName.Usable("Study"), shelves.create("  Study "))

        assertEquals(listOf(Folder(FolderId("f1"), "Study", 1L)), state().shelving.folders)
        shelves.show(Shelf.InFolder(FolderId("f1")))
        assertEquals(folder("Study"), state().folder)
    }

    @Test
    fun `a name that cannot be used makes no folder and says why`() {
        shelves.create("Study")

        assertEquals(FolderName.Blank, shelves.create("   "))
        assertEquals(FolderName.Taken, shelves.create("study"))

        assertEquals(1, state().shelving.folders.size)
        assertEquals(R.string.folder_name_blank, problemOf(FolderName.Blank))
        assertEquals(R.string.folder_name_taken, problemOf(FolderName.Taken))
        assertNull(problemOf(FolderName.Usable("ok")))
        assertNull(problemOf(null))
    }

    @Test
    fun `books are moved into a folder, between folders and out again`() {
        shelves.create("Study")
        shelves.create("Novels")

        shelves.move(setOf(a.id, b.id), folder("Study").id)
        assertEquals(listOf(a, b), state().shelving.booksOn(Shelf.InFolder(folder("Study").id), listOf(a, b)))

        shelves.move(setOf(b.id), folder("Novels").id)
        shelves.move(setOf(a.id), null)

        assertEquals(mapOf(b.id to folder("Novels").id), state().shelving.places)
    }

    @Test
    fun `books can go straight into a new folder and stay put when its name cannot be used`() {
        shelves.create("Study")

        assertEquals(FolderName.Taken, shelves.moveToNew(setOf(a.id), "Study"))
        assertTrue(state().shelving.places.isEmpty())

        assertEquals(FolderName.Usable("To read"), shelves.moveToNew(setOf(a.id), "To read"))
        assertEquals(mapOf(a.id to folder("To read").id), state().shelving.places)
    }

    @Test
    fun `a folder is renamed without losing its books`() {
        shelves.create("Study")
        shelves.create("Novels")
        shelves.move(setOf(a.id), folder("Study").id)

        assertEquals(FolderName.Taken, shelves.rename(folder("Study"), "novels"))
        assertEquals(FolderName.Usable("Work"), shelves.rename(folder("Study"), "Work"))

        assertEquals(listOf("Work", "Novels"), state().shelving.folders.map { it.name })
        assertEquals(mapOf(a.id to folder("Work").id), state().shelving.places)
    }

    @Test
    fun `removing the folder being looked at shows every book again and keeps the books`() {
        shelves.create("Study")
        shelves.move(setOf(a.id), folder("Study").id)
        shelves.show(Shelf.InFolder(folder("Study").id))

        shelves.remove(folder("Study"))

        assertEquals(Shelf.Everything, state().shown)
        assertTrue(state().shelving.folders.isEmpty())
        assertTrue(state().shelving.places.isEmpty())
    }

    @Test
    fun `a folder made while looking into another goes inside it and may reuse a name from elsewhere`() {
        shelves.create("Study")
        shelves.create("Notes")
        shelves.show(Shelf.InFolder(folder("Study").id))

        assertEquals(FolderName.Usable("Maths"), shelves.create("Maths"))
        assertEquals(FolderName.Usable("Notes"), shelves.create("Notes"), "the top's Notes is a different place")
        assertEquals(FolderName.Taken, shelves.create("maths"))

        val inside = state().shelving.folders.filter { it.parent == folder("Study").id }
        assertEquals(listOf("Maths", "Notes"), inside.map { it.name })
    }

    @Test
    fun `folders inside folders are offered stepped in for a column and spelled out for a row`() {
        shelves.create("Study")
        shelves.show(Shelf.InFolder(folder("Study").id))
        shelves.create("Maths")
        shelves.move(setOf(a.id), folder("Maths").id)

        val choices = shelfChoices(state(), listOf(a, b), "All books")

        assertEquals(listOf("All books (2)", "Study (0)", "Study › Maths (1)"), choices.map { it.pathWithCount })
        assertEquals(listOf("All books (2)", "Study (0)", "Maths (1)"), choices.map { it.nameWithCount })
        assertEquals(listOf(0, 0, 1), choices.map { it.depth })
    }

    @Test
    fun `a folder inside another is renamed among its own neighbours`() {
        shelves.create("Study")
        shelves.create("Notes")
        shelves.show(Shelf.InFolder(folder("Study").id))
        shelves.create("Maths")
        val maths = folder("Maths")

        assertEquals(FolderName.Usable("Notes"), shelves.rename(maths, "Notes"))

        assertEquals(folder("Study").id, state().shelving.folders.first { it.id == maths.id }.parent)
    }

    @Test
    fun `removing a folder removes the folders inside it and leaves their books in the library`() {
        shelves.create("Study")
        shelves.show(Shelf.InFolder(folder("Study").id))
        shelves.create("Maths")
        shelves.move(setOf(a.id), folder("Maths").id)
        shelves.show(Shelf.InFolder(folder("Maths").id))

        shelves.remove(folder("Study"))

        assertTrue(state().shelving.folders.isEmpty())
        assertTrue(state().shelving.places.isEmpty())
        assertEquals(Shelf.Everything, state().shown)
    }

    @Test
    fun `a folder is moved into another with its books and back to the top`() {
        shelves.create("Study")
        shelves.create("Novels")
        shelves.move(setOf(a.id), folder("Novels").id)

        val intoStudy = FolderMove.Allowed(folder("Novels").copy(parent = folder("Study").id))
        assertEquals(intoStudy, shelves.moveFolder(folder("Novels"), folder("Study").id))
        assertEquals(folder("Study").id, folder("Novels").parent)
        assertEquals(mapOf(a.id to folder("Novels").id), state().shelving.places)

        shelves.moveFolder(folder("Novels"), null)
        assertNull(folder("Novels").parent)
    }

    @Test
    fun `a folder that cannot be moved stays where it is and the reason is given`() {
        shelves.create("Study")
        shelves.create("Maths")
        shelves.show(Shelf.InFolder(folder("Study").id))
        shelves.create("Maths")
        val inner = state().shelving.folders.first { it.name == "Maths" && it.parent != null }

        assertEquals(FolderMove.IntoItself, shelves.moveFolder(folder("Study"), inner.id))
        assertEquals(FolderMove.NameTaken, shelves.moveFolder(inner, null))

        assertNull(folder("Study").parent)
        assertEquals(folder("Study").id, state().shelving.folders.first { it.id == inner.id }.parent)
        assertEquals(R.string.folder_move_name_taken, moveProblemOf(FolderMove.NameTaken))
        assertEquals(R.string.folder_move_into_itself, moveProblemOf(FolderMove.IntoItself))
        assertNull(moveProblemOf(null))
        assertNull(moveProblemOf(FolderMove.Allowed(inner)))
    }

    @Test
    fun `each shelf is offered with how many books it holds and the one on screen is marked`() {
        shelves.create("Study")
        shelves.create("Novels")
        shelves.move(setOf(a.id), folder("Study").id)
        shelves.show(Shelf.InFolder(folder("Study").id))

        val choices = shelfChoices(state(), listOf(a, b), "All books")

        assertEquals(listOf("All books (2)", "Study (1)", "Novels (0)"), choices.map { it.pathWithCount })
        assertEquals(listOf(false, true, false), choices.map { it.chosen })
        assertEquals(Shelf.Everything, choices.first().shelf)
        assertEquals(Shelf.InFolder(folder("Novels").id), choices.last().shelf)
    }
}
