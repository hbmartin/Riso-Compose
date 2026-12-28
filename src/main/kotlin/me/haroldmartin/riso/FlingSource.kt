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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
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
// and keeps the effect it would have had. The content has one call site whatever the factory is, because Compose starts
// content over when another call takes its place.
@Composable
internal fun ProvideFlingSources(content: @Composable () -> Unit) {
    val factory = LocalOverscrollFactory.current
    val named = remember(factory) { factory as? FlingSourceFactory ?: FlingSourceFactory(factory) }
    CompositionLocalProvider(LocalOverscrollFactory provides named, content = content)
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
    override val node: DelegatableNode = effect?.node ?: object : Modifier.Node() {}

    // The scope of the scrollable while a drag scrolls it. Leaving the composition cancels it, and then no fling comes.
    @Volatile
    private var dragScope: CoroutineScope? = null

    // Compose passes over the effect of a scrollable that can't scroll any more, unless the effect is in progress. A
    // drag that named its scrollable has to name it when it ends too, even if the content has got shorter by then.
    override val isInProgress: Boolean get() = dragScope?.isActive == true || effect?.isInProgress == true

    @Volatile
    private var isHorizontal: Boolean? = null

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (delta != Offset.Zero) isHorizontal = delta.y == 0f
        if (source != NestedScrollSource.UserInput || activeScrollSource.get() != null) {
            return dispatchScroll(delta = delta, source = source, performScroll = performScroll)
        }
        dragScope = node.node.takeIf { it.isAttached }?.coroutineScope
        activeScrollSource.set(node)
        return try {
            dispatchScroll(delta = delta, source = source, performScroll = performScroll)
        } finally {
            activeScrollSource.remove()
        }
    }

    // When one of these effects wraps another, the outer one names the scrolls, so it has to name the fling too.
    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        dragScope = null
        if (currentCoroutineContext()[FlingSource] != null) {
            dispatchFling(velocity = velocity, performFling = performFling)
        } else {
            withContext(FlingSource(scrollable = node, isHorizontal = isHorizontal)) {
                dispatchFling(velocity = velocity, performFling = performFling)
            }
        }
    }

    private fun dispatchScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset =
        if (effect == null) performScroll(delta) else effect.applyToScroll(delta, source, performScroll)

    private suspend fun dispatchFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        if (effect == null) {
            val _ = performFling(velocity)
        } else {
            effect.applyToFling(velocity, performFling)
        }
    }
}
