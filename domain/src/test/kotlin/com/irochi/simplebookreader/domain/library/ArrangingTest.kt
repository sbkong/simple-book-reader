package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ArrangingTest {
    private fun book(id: String, title: String, addedAt: Long) =
        Book(BookId(id), title, BookFormat.PDF, PageCount(10), addedAt)

    private val deep = book("deep", "Deep Learning", addedAt = 10)
    private val atlas = book("atlas", "atlas of the World", addedAt = 30)
    private val cooking = book("cooking", "Cooking for Two", addedAt = 20)
    private val korean = book("korean", "밑바닥부터 시작하는 딥러닝", addedAt = 5)
    private val shelf = listOf(deep, atlas, cooking, korean)
    private val reads = mapOf(deep.id to 100L, cooking.id to 300L)

    private fun titles(sought: String, order: BookOrder) = arranged(shelf, sought, order, reads).map { it.id.value }

    @Test
    fun `the book added last comes first until the reader chooses`() {
        assertEquals(Arrangement(BookOrder.ADDED, ShelfLook.GRID), Arrangement())
        assertEquals(listOf("atlas", "cooking", "deep", "korean"), titles("", BookOrder.ADDED))
    }

    @Test
    fun `by reading the book read last comes first and books never opened follow`() {
        assertEquals(listOf("cooking", "deep", "atlas", "korean"), titles("", BookOrder.READ))
    }

    @Test
    fun `by title capitals make no difference`() {
        assertEquals(listOf("atlas", "cooking", "deep", "korean"), titles("", BookOrder.TITLE))
    }

    @Test
    fun `looking for words shows only the books whose title holds them`() {
        assertEquals(listOf("cooking", "deep"), titles("ing", BookOrder.TITLE))
        assertEquals(listOf("korean"), titles("딥러닝", BookOrder.ADDED))
        assertEquals(emptyList<String>(), titles("gardening", BookOrder.ADDED))
    }

    @Test
    fun `capitals and spaces in what is looked for make no difference`() {
        assertEquals(listOf("deep"), titles("deeplearning", BookOrder.ADDED))
        assertEquals(listOf("deep"), titles("  DEEP  learn ", BookOrder.ADDED))
        assertEquals(listOf("korean"), titles("시작하는딥", BookOrder.ADDED))
        assertEquals(4, titles("   ", BookOrder.ADDED).size)
    }

    @Test
    fun `an arrangement is kept by the names of its choices and read back`() {
        for (order in BookOrder.entries) {
            for (look in ShelfLook.entries) {
                val arrangement = Arrangement(order, look)
                assertEquals(arrangement, Arrangement.decoded(arrangement.encoded()))
            }
        }
        assertEquals("TITLE,LIST", Arrangement(BookOrder.TITLE, ShelfLook.LIST).encoded())
    }

    @Test
    fun `what was never kept or cannot be read is as before the reader chose`() {
        assertEquals(Arrangement(), Arrangement.decoded(null))
        assertEquals(Arrangement(), Arrangement.decoded(""))
        assertEquals(Arrangement(), Arrangement.decoded("BY_WEIGHT,PILE"))
        assertEquals(Arrangement(BookOrder.TITLE), Arrangement.decoded("TITLE"))
        assertEquals(Arrangement(look = ShelfLook.LIST), Arrangement.decoded("?,LIST"))
    }
}
