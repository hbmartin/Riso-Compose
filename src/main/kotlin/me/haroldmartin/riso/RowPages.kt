@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import kotlin.math.abs

// Where a page starts: a row, and how far into it for a row taller than a page.
internal data class RowPosition(val index: Int, val offset: Int = 0)

// The rows from start.index until end are on the page. A null next means the page reaches the end of the list.
internal data class RowPage(val start: RowPosition, val end: Int, val next: RowPosition?)

// One page turned forward. rowsBack is how far the page it left lies above the page it reached.
internal data class PageStep(val key: Any, val offset: Int, val rowsBack: Int)

// Finds page breaks from the rows around the current page only, so a turn costs the same anywhere in a long list.
// Heights come from the rows' own measurements in this layout pass and are never kept, so a row that changes height
// can't leave a stale break behind.
@Suppress("NoCallbacksInFunctions")
internal class RowPages(private val count: Int, private val viewport: Int, private val height: (Int) -> Int) {
    // Fits as many whole rows as the viewport holds. A row taller than the viewport takes pages of its own, one slice
    // each, so its text is never split between a slice and its neighbors.
    @Suppress("AvoidVarsExceptWithDelegate")
    fun from(start: RowPosition): RowPage {
        val first = height(start.index)
        if (first > viewport) {
            val nextOffset = start.offset.toLong() + viewport
            val next = if (nextOffset < first) start.copy(offset = nextOffset.toInt()) else rowAt(start.index + 1)
            return RowPage(start = start, end = start.index + 1, next = next)
        }
        var used = first
        var end = start.index + 1
        while (end < count) {
            val row = height(end)
            if (row > viewport - used) break
            used += row
            end++
        }
        return RowPage(start = start.copy(offset = 0), end = end, next = rowAt(end))
    }

    // The start of the page that ends where this position starts, or null at the start of the list.
    fun before(position: RowPosition): RowPosition? = when {
        position.offset > 0 -> position.copy(offset = sliceStart(position.offset))
        position.index > 0 -> endingWith(position.index - 1)
        else -> null
    }

    // Fills a page upward from its last row, or takes the last slice of a row taller than the viewport.
    @Suppress("AvoidVarsExceptWithDelegate")
    private fun endingWith(last: Int): RowPosition {
        var used = height(last)
        if (used > viewport) return RowPosition(index = last, offset = sliceStart(used))
        var start = last
        while (start > 0) {
            val row = height(start - 1)
            if (row > viewport - used) break
            used += row
            start--
        }
        return RowPosition(start)
    }

    // Keeps an offset inside its row, on a slice boundary, after the row or the viewport changes height.
    fun settle(position: RowPosition): RowPosition {
        if (position.offset == 0) return position
        val row = height(position.index)
        val isOversized = row > viewport && viewport > 0
        val offset = if (isOversized) position.offset.coerceAtMost(row - 1) / viewport * viewport else 0
        return position.copy(offset = offset)
    }

    // The last slice boundary strictly above an offset in an oversized row.
    private fun sliceStart(offset: Int): Int = if (viewport > 0) (offset - 1) / viewport * viewport else 0

    private fun rowAt(index: Int): RowPosition? = if (index < count) RowPosition(index) else null
}

// A row that was on screen: where it was, and where it is in the new list.
private data class Survivor(val key: Any, val index: Int, val shift: Int)

// Finds where the rows that were on screen went in a new list, so the page can keep its place. Usually the top row
// decides. When it's gone, the next row that's left does. A row that moved away from the others, such as a finished
// item sorted to the bottom, doesn't take the page with it: the start has to move the way most of the rows did.
internal fun survivingStart(items: KeyedItems<*>, shownKeys: List<Any>, oldIndex: Int): Pair<Int, Any>? {
    val survivors = shownKeys.mapIndexedNotNull { place, key ->
        items.indexOf(key)?.let { index -> Survivor(key = key, index = index, shift = index - oldIndex - place) }
    }

    fun follows(leader: Survivor, other: Survivor): Boolean {
        val distance = leader.shift.toLong() - other.shift
        return distance < shownKeys.size && distance > -shownKeys.size
    }

    val leader = survivors.maxWithOrNull(
        compareBy<Survivor> { candidate -> survivors.count { follows(leader = candidate, other = it) } }
            .thenByDescending { candidate -> abs(candidate.shift.toLong()) }
            // With two rows that swapped places, start at the one that's now first, which shows both.
            .thenByDescending { candidate -> candidate.index },
    ) ?: return null
    return survivors.firstOrNull { follows(leader = leader, other = it) }?.let { it.index to it.key }
}
