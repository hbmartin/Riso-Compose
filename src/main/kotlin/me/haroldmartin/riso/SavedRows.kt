@file:Suppress("MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

// The most rows without an item whose state is saved. Those of a filtered list fit, and stay small in a Bundle.
private const val MAX_ABSENT_ROWS = 100

// Keeps what a row holds with rememberSaveable while the row is away, also when its item left the list, because a
// filter or a refresh often brings the item back. Each save drops the rows over the limit that aren't listed, first the
// ones that were shown first, so the state doesn't grow with every row the list ever showed. It can't drop them all:
// hiding a pane or going to another screen is a save too, and looks the same from here as Android saving the app.
@Composable
internal fun rememberSavedRows(items: KeyedItems<*>): SaveableStateHolder {
    val currentItems by rememberUpdatedState(items)
    val parent = LocalSaveableStateRegistry.current
    // An empty list may still be loading.
    val isGone = { key: Any -> currentItems.size > 0 && currentItems.indexOf(key) == null }
    val create = { restored: Map<String, List<Any?>>? ->
        val registry = SaveableStateRegistry(restoredValues = restored) { parent?.canBeSaved(it) ?: true }
        SavedRowsRegistry(registry = registry, isGone = isGone)
    }
    val registry = rememberSaveable(
        parent,
        saver = Saver(save = { it.performSave().ifEmpty { null } }, restore = create),
    ) { create(null) }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
        registry.rows = rememberSaveableStateHolder()
    }
    return checkNotNull(registry.rows)
}

// Stands between the rows and the app's registry, to drop rows right before they're saved.
@Suppress("AvoidVarsExceptWithDelegate")
private class SavedRowsRegistry(private val registry: SaveableStateRegistry, private val isGone: (Any) -> Boolean) :
    SaveableStateRegistry by registry {
    var rows: SaveableStateHolder? = null

    override fun performSave(): Map<String, List<Any?>> {
        rows?.run { keys.filter(isGone).dropLast(MAX_ABSENT_ROWS).forEach(::removeState) }
        return registry.performSave()
    }
}
