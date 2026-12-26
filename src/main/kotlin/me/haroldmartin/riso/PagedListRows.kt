@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.channels.Channel

@Composable
internal fun <T> rememberRowContents(
    items: KeyedItems<T>,
    place: ListPlace,
    itemContent: @Composable (T) -> Unit,
): RowContents<T> {
    val currentItems by rememberUpdatedState(items)
    val currentContent by rememberUpdatedState(itemContent)
    val savedRows = rememberSaveableStateHolder()
    val contents = remember(key1 = place, key2 = savedRows) {
        RowContents<T>(
            place = place,
            savedRows = savedRows,
            isListed = { key, expectedIndex -> currentItems.contains(key = key, expectedIndex = expectedIndex) },
            itemContent = { item -> currentContent(item) },
        )
    }
    SideEffect { contents.pruneSaved(items) }
    LaunchedEffect(contents) {
        // The rows are on screen by the time this resumes. Try candidates in order until one takes focus.
        for (candidates in contents.focusMoves) contents.focus(candidates)
    }
    return contents
}

// Keeps each row's content lambda while its item stays equal, so another layout pass doesn't recompose the row.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class RowContents<T>(
    private val place: ListPlace,
    private val savedRows: SaveableStateHolder,
    private val isListed: (Any, Int) -> Boolean,
    private val itemContent: @Composable (T) -> Unit,
) {
    val focusMoves: Channel<List<Any>> = Channel(Channel.CONFLATED)
    private val rows = mutableMapOf<Any, Row<T>>()
    private val rowIndexes = mutableMapOf<Any, Int>()
    private val savedKeys = mutableMapOf<Any, Int>()
    private var lastPrunedItems: KeyedItems<T>? = null

    fun row(key: Any, index: Int, item: T): @Composable () -> Unit {
        rowIndexes[key] = index
        val existing = rows[key]
        val row = if (existing != null && existing.item == item) {
            existing
        } else {
            create(key = key, item = item).also { rows[key] = it }
        }
        return row.content
    }

    fun moveFocus(candidates: List<Any>) {
        if (candidates.isEmpty()) return
        place.isFocusMoving = focusMoves.trySend(candidates).isSuccess
    }

    fun focus(candidates: List<Any>) {
        var index = 0
        var isFocused = false
        while (index < candidates.size && !isFocused) {
            val key = candidates[index]
            val row = rows[key]
            if (row != null) {
                row.focusRequester.requestFocus()
                isFocused = place.focusedKey == key
            }
            index++
        }
        place.isFocusMoving = false
    }

    // Forgets the rows this layout pass didn't use, so paging through a long list doesn't collect them all.
    fun retain(keys: Set<Any>) {
        rows.keys.retainAll(keys)
        rowIndexes.keys.retainAll(keys)
    }

    // Drops saved row state for keys that are no longer in items, avoiding unbounded SaveableStateHolder growth
    // without building the full key index while existing keys stay at their last known positions.
    fun pruneSaved(items: KeyedItems<T>) {
        if (items === lastPrunedItems || savedKeys.isEmpty()) {
            lastPrunedItems = items
            return
        }
        lastPrunedItems = items
        val iterator = savedKeys.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val expected = entry.value
            if (expected in 0 until items.size && items.key(expected) == entry.key) continue
            val moved = items.indexOf(entry.key)
            if (moved == null) {
                savedRows.removeState(entry.key)
                iterator.remove()
            } else {
                entry.setValue(moved)
            }
        }
    }

    private fun create(key: Any, item: T): Row<T> {
        val focusRequester = rows[key]?.focusRequester ?: FocusRequester()
        return Row(item = item, focusRequester = focusRequester) {
            // A removed row recomposes once more before the next layout pass drops it. The caller's content may no
            // longer be able to draw its item by then.
            val isStillListed by remember { derivedStateOf { isListed(key, rowIndexes[key] ?: -1) } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focus -> onRowFocusChanged(key = key, hasFocus = focus.hasFocus) }
                    .focusGroup(),
            ) {
                if (isStillListed) SavedRow(key = key, index = rowIndexes[key] ?: -1, item = item)
            }
        }
    }

    // A removed row keeps its claim to focus until the layout pass has handed it on. Before that pass, Android may give
    // focus to any other row, because the focused view just lost it.
    private fun onRowFocusChanged(key: Any, hasFocus: Boolean) {
        val focused = place.focusedKey
        val focusedIndex = focused?.let { rowIndexes[it] } ?: -1
        val isHandingOn = focused != null && !isListed(focused, focusedIndex)
        when {
            isHandingOn -> Unit
            hasFocus -> place.focusedKey = key
            focused == key -> place.focusedKey = null
        }
    }

    // Brings back what the row kept with rememberSaveable when its page returns, as a lazy list does.
    @Composable
    private fun SavedRow(key: Any, index: Int, item: T) {
        if (LocalSaveableStateRegistry.current?.canBeSaved(key) == true) {
            savedKeys[key] = index
            savedRows.SaveableStateProvider(key) { itemContent(item) }
        } else {
            itemContent(item)
        }
    }

    private data class Row<T>(val item: T, val focusRequester: FocusRequester, val content: @Composable () -> Unit)
}

@Suppress("AvoidMutableCollections")
internal class MeasuredRows<T>(
    private val scope: SubcomposeMeasureScope,
    private val width: Int,
    private val items: KeyedItems<T>,
    private val contents: RowContents<T>,
) {
    private val placeables = mutableMapOf<Int, Placeable>()

    fun height(index: Int): Int = row(index).height

    fun measuredKeys(): Set<Any> = placeables.keys.mapTo(mutableSetOf(), items::key)

    // A row can be placed only once. One that's also on the page placed before, besides, stays with that page.
    fun place(page: RowPage, top: Int, placement: Placeable.PlacementScope, besides: RowPage? = null) {
        val indexes = page.start.index until page.end
        val shown = indexes.map(::row)
        // The top of each row: the heights of the rows above it, added up.
        val tops = shown.runningFold(initial = top - page.start.offset) { y, row -> y + row.height }
        with(placement) {
            indexes.forEachIndexed { place, index ->
                val isPlaced = besides != null && index in besides.start.index until besides.end
                if (!isPlaced) shown[place].placeRelative(x = 0, y = tops[place])
            }
        }
    }

    private fun row(index: Int): Placeable = placeables.getOrPut(index) {
        val key = items.key(index)
        val nodes = scope.subcompose(
            slotId = key,
            content = contents.row(key = key, index = index, item = items[index]),
        )
        checkNotNull(nodes.singleOrNull()).measure(Constraints.fixedWidth(width))
    }
}
