package me.haroldmartin.riso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RowPagesTest {
    private val measured = mutableSetOf<Int>()

    private fun pages(viewport: Int, heights: List<Int>) = RowPages(count = heights.size, viewport = viewport) { index ->
        measured += index
        heights[index]
    }

    @Test
    fun `a page holds the whole rows that fit`() {
        val pages = pages(viewport = 100, heights = listOf(40, 60, 50, 51, 10))

        assertEquals(RowPage(RowPosition(0), end = 2, next = RowPosition(2)), pages.from(RowPosition(0)))
        assertEquals(RowPage(RowPosition(2), end = 3, next = RowPosition(3)), pages.from(RowPosition(2)))
        assertEquals(RowPage(RowPosition(3), end = 5, next = null), pages.from(RowPosition(3)))
    }

    @Test
    fun `a tall row takes pages of its own`() {
        val pages = pages(viewport = 100, heights = listOf(10, 250, 10))

        assertEquals(RowPosition(1), pages.from(RowPosition(0)).next)
        assertEquals(RowPosition(1, offset = 100), pages.from(RowPosition(1)).next)
        assertEquals(RowPosition(1, offset = 200), pages.from(RowPosition(1, offset = 100)).next)
        assertEquals(RowPosition(2), pages.from(RowPosition(1, offset = 200)).next)
    }

    @Test
    fun `going back retraces every page when rows break the same way`() {
        val pages = pages(viewport = 100, heights = listOf(50, 50, 250, 50, 50))

        val back = generateSequence(pages.before(RowPosition(5))) { start -> pages.before(start) }.toList()

        assertEquals(
            listOf(
                RowPosition(3),
                RowPosition(2, offset = 200),
                RowPosition(2, offset = 100),
                RowPosition(2),
                RowPosition(0),
            ),
            back,
        )
        assertNull(pages.before(RowPosition(0)))
    }

    @Test
    fun `a page break measures only the rows around it`() {
        val pages = pages(viewport = 100, heights = List(5_000) { 25 })

        pages.from(RowPosition(4_000))
        pages.before(RowPosition(4_000))

        assertEquals((3_995..4_004).toSet(), measured)
    }

    @Test
    fun `an offset settles on a slice of its row`() {
        val pages = pages(viewport = 100, heights = listOf(250, 80))

        assertEquals(RowPosition(0, offset = 100), pages.settle(RowPosition(0, offset = 199)))
        assertEquals(RowPosition(0, offset = 200), pages.settle(RowPosition(0, offset = 900)))
        assertEquals(RowPosition(1), pages.settle(RowPosition(1, offset = 40)))
    }

    @Test
    fun `rows without height still make progress`() {
        val pages = pages(viewport = 100, heights = List(4) { 0 })

        assertEquals(RowPage(RowPosition(0), end = 4, next = null), pages.from(RowPosition(0)))
        assertEquals(RowPosition(0), pages.before(RowPosition(4)))
    }

    private fun start(before: List<String>, page: IntRange, after: List<String>): String? = survivingStart(
        items = KeyedItems(items = after, itemKey = { it }),
        shownKeys = before.slice(page),
        oldIndex = page.first,
    )?.second as String?

    @Test
    fun `the start follows its row and then the next row left`() {
        val before = ('a'..'j').map(Char::toString)

        assertEquals("d", start(before, 3..5, after = listOf("x", "y") + before))
        assertEquals("e", start(before, 3..5, after = before - "d"))
        assertEquals("f", start(before, 3..5, after = before - "d" - "e"))
        assertNull(start(before, 3..5, after = before - "d" - "e" - "f"))
    }

    @Test
    fun `a row sorted far away doesn't take the page with it`() {
        val before = (0 until 200).map(Int::toString)

        assertEquals("41", start(before, 40..44, after = before - "40" + "40"))
        // When the whole page moves, the page goes with it.
        val moved = before.slice(40..44)
        assertEquals("40", start(before, 40..44, after = before - moved.toSet() + moved))
    }

    @Test
    fun `a row sorted just past the page doesn't take the page with it`() {
        val before = (0 until 8).map(Int::toString)

        assertEquals("5", start(before, 4..7, after = before - "4" + "4"))
        // On a page of two, either row could be the one that moved. Starting at the first shows both.
        assertEquals("7", start(before, 6..7, after = before - "6" + "6"))
    }

    @Test
    fun `a page of one row stays with that row wherever it goes`() {
        val before = (0 until 50).map(Int::toString)

        assertTrue(start(before, 10..10, after = before - "10" + "10") == "10")
    }

    @Test
    fun `contains checks expected index before indexing the whole list`() {
        var keyCalls = 0
        val items = KeyedItems(items = (0 until 5_000).toList()) { item ->
            keyCalls++
            item
        }

        assertTrue(items.contains(key = 4_000, expectedIndex = 4_000))
        assertEquals(1, keyCalls)
        assertTrue(items.contains(key = 4_000, expectedIndex = 10))
        assertEquals(false, items.contains(key = 9_999, expectedIndex = 10))
    }
}
