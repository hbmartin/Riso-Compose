package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList

// A list's items with their keys. Looking up a key builds an index of the whole list, once, and only after a change
// that moved the rows on screen.
internal class KeyedItems<T>(private val items: List<T>, private val itemKey: (T) -> Any) {
    val size: Int get() = items.size

    private val indexes: Map<Any, Int> by lazy(LazyThreadSafetyMode.NONE) {
        items.withIndex().associate { (index, item) -> itemKey(item) to index }
    }

    operator fun get(index: Int): T = items[index]

    fun key(index: Int): Any = itemKey(items[index])

    fun indexOf(key: Any): Int? = indexes[key]

    // Checks the row's last known index before building the full map, so steady renders stay O(1).
    fun contains(key: Any, expectedIndex: Int): Boolean {
        val isAtExpected = expectedIndex in 0 until items.size && itemKey(items[expectedIndex]) == key
        return isAtExpected || indexOf(key) != null
    }
}

// A snapshot list changes in place, so take its contents as they are now. Reading them recomposes this on a change.
@Composable
@Suppress("AvoidMutableCollections")
internal fun <T> rememberKeyedItems(items: List<T>, itemKey: (T) -> Any): KeyedItems<T> {
    val current = if (items is SnapshotStateList) items.toList() else items
    return remember(key1 = current, key2 = itemKey) { KeyedItems(items = current, itemKey = itemKey) }
}
