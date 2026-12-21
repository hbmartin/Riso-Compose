@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

internal data class RowPosition(val index: Int, val offset: Int = 0) : Comparable<RowPosition> {
    override fun compareTo(other: RowPosition): Int =
        if (index == other.index) offset.compareTo(other.offset) else index.compareTo(other.index)
}

internal data class RowPage(val start: RowPosition, val end: Int, val next: RowPosition?)

// Keep heights and breaks separately so a changed row can invalidate the boundaries without remeasuring the prefix.
// Only the prefix needed for the requested page is measured.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate", "NoCallbacksInFunctions")
internal class WholeRowPages(private val count: Int, private val viewport: Int) {
    private val pages = mutableListOf<RowPage>()
    private val heights = mutableMapOf<Int, Int>()

    val total: Int? get() = pages.lastOrNull()?.let { last -> pages.size.takeIf { last.next == null } }

    fun recordHeight(index: Int, height: Int): Boolean {
        val previous = heights.put(key = index, value = height)
        if (previous == null || previous == height) return false
        pages.clear()
        return true
    }

    fun height(index: Int, measure: (Int) -> Int): Int = heights.getOrPut(index) { measure(index) }

    fun containing(position: RowPosition, measure: (Int) -> Int): Int {
        if (pages.isEmpty()) discover(RowPosition(0), measure)
        var next = pages.lastOrNull()?.next
        while (next != null && next <= position) {
            discover(next, measure)
            next = pages.lastOrNull()?.next
        }
        val index = pages.binarySearch { it.start.compareTo(position) }
        return if (index >= 0) index else (-index - 2).coerceAtLeast(0)
    }

    fun page(index: Int, measure: (Int) -> Int): RowPage {
        if (pages.isEmpty()) discover(RowPosition(0), measure)
        while (index >= pages.size) {
            val next = pages.lastOrNull()?.next ?: error("Page $index has no rows.")
            discover(next, measure)
        }
        return pages[index]
    }

    private fun discover(start: RowPosition, measure: (Int) -> Int) {
        val firstHeight = height(start.index, measure)
        if (firstHeight > viewport) {
            val nextOffset = start.offset.toLong() + viewport
            val next = if (nextOffset < firstHeight) {
                RowPosition(index = start.index, offset = nextOffset.toInt())
            } else {
                after(start.index + 1)
            }
            pages.add(RowPage(start = start, end = start.index + 1, next = next))
            return
        }
        var used = firstHeight
        var index = start.index + 1
        while (index < count) {
            val height = height(index, measure)
            if (height > viewport - used) break
            used += height
            index++
        }
        pages.add(RowPage(start = start, end = index, next = after(index)))
    }

    private fun after(index: Int): RowPosition? = if (index < count) RowPosition(index) else null
}
