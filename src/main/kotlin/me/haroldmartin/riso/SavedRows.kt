@file:Suppress("MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
// filter or a refresh often brings the item back. Evicts the least-recently-shown absent rows over the limit on save
// (and periodically in memory as new rows appear), preserving recency order across Bundle restoration. It can't drop
// all absent rows on save: hiding a pane or going to another screen is a save too, and looks the same from here as
// Android saving the app.
@Composable
@Suppress("AvoidMutableCollections")
internal fun rememberSavedRows(items: KeyedItems<*>): SaveableStateHolder {
    val currentItems by rememberUpdatedState(items)
    val parent = LocalSaveableStateRegistry.current
    val state = remember(parent) { SavedRowsState(items = { currentItems }) }
    val saver = remember(parent, state) {
        Saver<SavedRowsState.Registry, Map<String, List<Any?>>>(
            save = { it.performSave().ifEmpty { null } },
            restore = { restored -> state.createRegistry(parent = parent, restored = restored) },
        )
    }
    val registry = rememberSaveable(parent, saver = saver) {
        state.createRegistry(parent = parent, restored = null)
    }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
        val keyOrder = rememberSaveable(saver = keyOrderSaver) { LinkedHashSet<Any>() }
        val holder = rememberSaveableStateHolder()
        state.attached = remember(state, holder, keyOrder) {
            state.createAttachment(holder = holder, keyOrder = keyOrder)
        }
    }
    SideEffect {
        if (items.size > 0) state.hasSeenItems = true
    }
    return checkNotNull(state.attached).wrapped
}

@Suppress("AvoidMutableCollections")
private val keyOrderSaver: Saver<LinkedHashSet<Any>, List<Any>> = Saver(
    save = { keys -> keys.toList().ifEmpty { null } },
    restore = { saved -> LinkedHashSet(saved) },
)

@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
private class SavedRowsState(private val items: () -> KeyedItems<*>) {
    private var addedSincePrune = 0

    var attached: Attachment? = null
    var hasSeenItems = false

    fun createRegistry(parent: SaveableStateRegistry?, restored: Map<String, List<Any?>>?): Registry {
        val registry = SaveableStateRegistry(restoredValues = restored) { parent?.canBeSaved(it) ?: true }
        return Registry(registry = registry, onBeforeSave = ::prune)
    }

    fun createAttachment(holder: SaveableStateHolder, keyOrder: LinkedHashSet<Any>): Attachment {
        val savedRows = Holder(holder = holder, onShow = ::recordShown, onHide = ::touch)
        return Attachment(rows = holder, keyOrder = keyOrder, wrapped = savedRows)
    }

    private fun recordShown(key: Any) {
        val order = attached?.keyOrder ?: return
        val isNew = !order.remove(key)
        order.add(key)
        if (isNew) {
            addedSincePrune++
            if (addedSincePrune >= MAX_ABSENT_ROWS) {
                prune()
                addedSincePrune = 0
            }
        }
    }

    private fun touch(key: Any) {
        val order = attached?.keyOrder ?: return
        order.remove(key)
        order.add(key)
    }

    private fun prune() {
        val active = attached ?: return
        val current = items()
        // An empty list that hasn't shown items yet after restoration may still be loading.
        if (current.size == 0 && !hasSeenItems) return
        val activeKeys = active.rows.keys
        active.keyOrder.retainAll(activeKeys)
        val untracked = activeKeys.filter { it !in active.keyOrder }
        val ordered = untracked + active.keyOrder
        val isGone = { key: Any -> current.size == 0 || current.indexOf(key) == null }
        ordered.filter(isGone).dropLast(MAX_ABSENT_ROWS).forEach { key ->
            active.rows.removeState(key)
            active.keyOrder.remove(key)
        }
    }

    data class Attachment(
        val rows: SaveableStateHolder,
        val keyOrder: LinkedHashSet<Any>,
        val wrapped: SaveableStateHolder,
    )

    private class Holder(
        private val holder: SaveableStateHolder,
        private val onShow: (Any) -> Unit,
        private val onHide: (Any) -> Unit,
    ) : SaveableStateHolder by holder {
        @Composable
        override fun SaveableStateProvider(key: Any, content: @Composable () -> Unit) {
            holder.SaveableStateProvider(key, content)
            DisposableEffect(key) {
                onShow(key)
                onDispose { onHide(key) }
            }
        }
    }

    // Stands between the rows and the app's registry, to drop rows right before they're saved.
    class Registry(private val registry: SaveableStateRegistry, private val onBeforeSave: () -> Unit) :
        SaveableStateRegistry by registry {
        override fun performSave(): Map<String, List<Any?>> {
            onBeforeSave()
            return registry.performSave()
        }
    }
}
