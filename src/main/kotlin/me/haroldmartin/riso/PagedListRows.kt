@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
            isListed = { key -> currentItems.indexOf(key) != null },
            itemContent = { item -> currentContent(item) },
        )
    }
    LaunchedEffect(contents) {
        // The rows are on screen by the time this resumes. A row with nothing focusable in it just doesn't take focus.
        for (key in contents.focusMoves) contents.focus(key)
    }
    return contents
}

// Keeps each row's content lambda while its item stays equal, so another layout pass doesn't recompose the row.
@Suppress("AvoidMutableCollections")
internal class RowContents<T>(
    private val place: ListPlace,
    private val savedRows: SaveableStateHolder,
    private val isListed: (Any) -> Boolean,
    private val itemContent: @Composable (T) -> Unit,
) {
    val focusMoves: Channel<Any> = Channel(Channel.CONFLATED)
    private val rows = mutableMapOf<Any, Row<T>>()

    fun row(key: Any, item: T): @Composable () -> Unit {
        val row = rows[key]?.takeIf { it.item == item } ?: create(key = key, item = item).also { rows[key] = it }
        return row.content
    }

    fun moveFocus(key: Any) {
        place.isFocusMoving = focusMoves.trySend(key).isSuccess
    }

    fun focus(key: Any) {
        rows[key]?.run { focusRequester.requestFocus() }
        place.isFocusMoving = false
    }

    // Forgets the rows this layout pass didn't use, so paging through a long list doesn't collect them all.
    fun retain(keys: Set<Any>) {
        rows.keys.retainAll(keys)
    }

    private fun create(key: Any, item: T): Row<T> {
        val focusRequester = rows[key]?.focusRequester ?: FocusRequester()
        return Row(item = item, focusRequester = focusRequester) {
            // A removed row recomposes once more before the next layout pass drops it. The caller's content may no
            // longer be able to draw its item by then.
            val isStillListed by remember { derivedStateOf { isListed(key) } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focus -> onRowFocusChanged(key = key, hasFocus = focus.hasFocus) }
                    .focusGroup(),
            ) {
                if (isStillListed) SavedRow(key = key, item = item)
            }
        }
    }

    // A removed row keeps its claim to focus until the layout pass has handed it on. Before that pass, Android may give
    // focus to any other row, because the focused view just lost it.
    private fun onRowFocusChanged(key: Any, hasFocus: Boolean) {
        val focused = place.focusedKey
        val isHandingOn = focused != null && !isListed(focused)
        when {
            isHandingOn -> Unit
            hasFocus -> place.focusedKey = key
            focused == key -> place.focusedKey = null
        }
    }

    // Brings back what the row kept with rememberSaveable when its page returns, as a lazy list does.
    @Composable
    private fun SavedRow(key: Any, item: T) {
        if (LocalSaveableStateRegistry.current?.canBeSaved(key) == true) {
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
        val nodes = scope.subcompose(slotId = key, content = contents.row(key = key, item = items[index]))
        checkNotNull(nodes.singleOrNull()).measure(Constraints.fixedWidth(width))
    }
}
