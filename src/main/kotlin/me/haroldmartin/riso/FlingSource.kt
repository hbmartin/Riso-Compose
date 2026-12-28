@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

// Names the scrollable behind a fling and its axis in the fling's coroutine, because Compose doesn't tell the nested
// scroll connections around a scrollable which one a fling comes from.
internal class FlingSource(val scrollable: DelegatableNode, val isHorizontal: Boolean? = null) :
    AbstractCoroutineContextElement(FlingSource) {
    companion object Key : CoroutineContext.Key<FlingSource>
}

// Tracks the outermost scrollable currently dispatching a user scroll through its overscroll effect.
private val activeScrollSource = ThreadLocal<DelegatableNode?>()

internal fun currentScrollSource(): DelegatableNode? = activeScrollSource.get()

// Every overflowing scroll container passes its scrolls and flings through its overscroll effect, and makes the
// effect's node part of its own. So content that takes its effect from the theme names its scrolls and flings here,
// and keeps the effect it would have had.
@Composable
internal fun ProvideFlingSources(content: @Composable () -> Unit) {
    val factory = LocalOverscrollFactory.current
    if (factory is FlingSourceFactory) {
        content()
    } else {
        CompositionLocalProvider(
            LocalOverscrollFactory provides remember(factory) { FlingSourceFactory(factory) },
            content = content,
        )
    }
}

// For a scrollable without an overscroll effect. Draws nothing and changes no scroll.
@Composable
internal fun rememberFlingSourceEffect(): OverscrollEffect = remember { FlingSourceEffect(effect = null) }

private data class FlingSourceFactory(private val factory: OverscrollFactory?) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect =
        FlingSourceEffect(effect = factory?.createOverscrollEffect())
}

@Suppress("AvoidVarsExceptWithDelegate", "NoCallbacksInFunctions")
private class FlingSourceEffect(private val effect: OverscrollEffect?) : OverscrollEffect {
    override val isInProgress: Boolean get() = effect?.isInProgress == true
    override val node: DelegatableNode = effect?.node ?: object : Modifier.Node() {}

    @Volatile
    private var isHorizontal: Boolean? = null

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (delta != Offset.Zero) isHorizontal = delta.y == 0f
        if (source != NestedScrollSource.UserInput || activeScrollSource.get() != null) {
            return dispatchScroll(delta = delta, source = source, performScroll = performScroll)
        }
        activeScrollSource.set(node)
        return try {
            dispatchScroll(delta = delta, source = source, performScroll = performScroll)
        } finally {
            activeScrollSource.remove()
        }
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        withContext(FlingSource(scrollable = node, isHorizontal = isHorizontal)) {
            if (effect == null) performFling(velocity) else effect.applyToFling(velocity, performFling)
        }
    }

    private fun dispatchScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset =
        if (effect == null) performScroll(delta) else effect.applyToScroll(delta, source, performScroll)
}
