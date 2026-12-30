@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

// Publishes a scroll's page to its state, and turns its pages for it. A turn reports the page number it left and the
// page it reached.
@Composable
internal fun observePaging(
    scroll: ScrollState,
    paging: RisoPaging,
    state: RisoPageState,
    onPageTurn: (Int, RisoPageInfo) -> Unit,
): PageObservation {
    val overlap by rememberUpdatedState(paging.overlapPx())
    val isSnapping by rememberUpdatedState(paging.snap)
    val currentOnPageTurn by rememberUpdatedState(onPageTurn)
    return remember(scroll, state) {
        PageObservation(
            scroll = scroll,
            state = state,
            overlap = { overlap },
            isSnapping = { isSnapping },
            onPageTurn = { previousPage, page -> currentOnPageTurn(previousPage, page) },
        )
    }
}

// A modifier can be built outside the conditional that shows its scroll. Only the attached region owns the pager.
internal data class PageObserver(val observation: PageObservation) : ModifierNodeElement<PageObserverNode>() {
    override fun create(): PageObserverNode = PageObserverNode(observation)

    override fun update(node: PageObserverNode) {
        node.update(observation)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageObserver"
    }
}

@Suppress("AvoidVarsExceptWithDelegate")
internal class PageObserverNode(initial: PageObservation) : Modifier.Node() {
    private var observation = initial

    override fun onAttach() {
        observation.attach(coroutineScope)
    }

    override fun onDetach() {
        observation.detach()
    }

    fun update(next: PageObservation) {
        if (isAttached) {
            coroutineScope.coroutineContext.cancelChildren()
            observation.detach()
            next.attach(coroutineScope)
        }
        observation = next
    }
}

// Where a pane is, and the sizes that decide its pages.
internal data class PanePlace(val offset: Int, val size: PaneSize) {
    val page: RisoPageInfo? get() = size.pageAt(offset)
    val isSnapped: Boolean get() = page != null && offset == size.snap(offset)
}

// How far the content scrolls, how much of it shows, and what the overlap between two pages takes from that.
internal data class PaneSize(val maxOffset: Int, val viewport: Int, val overlap: Int) {
    val step: Int get() = pageStep(viewport = viewport, overlap = overlap)
}

private fun PaneSize.pageAt(offset: Int): RisoPageInfo? {
    if (viewport <= 0 || maxOffset == Int.MAX_VALUE) return null
    val total = 1 + ((maxOffset.toLong() + step - 1) / step).toInt()
    val number = if (offset >= maxOffset) total else offset / step + 1
    return RisoPageInfo(number = number, total = total, hasPrevious = offset > 0, hasNext = offset < maxOffset)
}

private fun PaneSize.snap(offset: Int): Int = nearestPage(value = offset, max = maxOffset, step = step)

internal class PageObservation(
    private val scroll: ScrollState,
    private val state: RisoPageState,
    private val overlap: () -> Int,
    private val isSnapping: () -> Boolean,
    private val onPageTurn: (Int, RisoPageInfo) -> Unit,
) {
    val gesture = PaneGesture(place = ::place, isSnapping = isSnapping)

    @Suppress("AvoidVarsExceptWithDelegate")
    private var settled: PanePlace? = null

    @Suppress("AvoidVarsExceptWithDelegate")
    private var owner: CoroutineScope? = null

    fun attach(scope: CoroutineScope) {
        state.attach { isForward -> turn(isForward) }
        owner = scope
        scope.launch {
            // Skip the positions a scroll or a drag passes through, so an indicator changes once per move.
            snapshotFlow { if (scroll.isScrollInProgress || gesture.isActive) null else place() }
                .collect { place -> if (place != null) settle(place) }
        }
    }

    fun detach() {
        owner = null
        state.detach()
        settled = null
        gesture.consume()
    }

    fun turn(isForward: Boolean) {
        owner?.launch { move(isForward = isForward, snap = isSnapping()) }
    }

    private fun place(): PanePlace = PanePlace(
        offset = scroll.value,
        size = PaneSize(maxOffset = scroll.maxValue, viewport = scroll.viewportSize, overlap = overlap()),
    )

    // Catches every scroll but a move: a drag's, also a cancelled one's, a mouse wheel's or an accessibility service's.
    // When the content or the pane changed size, that's what changed the page.
    private fun settle(place: PanePlace) {
        if (place.page == null && place.size.viewport != 0) return
        val known = settled
        val drag = gesture.consume()
        // The size can also change for the snap alone, and be back by now.
        val snapSize = drag?.flungTo?.size ?: place.size
        val before = when {
            known == null -> null

            known.size == place.size && snapSize == place.size -> known.page

            // If the pane itself never moved, the size change alone moved the page.
            place.offset == known.offset -> null

            // The size changed during a drag, so compare with the page the pane would be on now without the drag.
            drag != null -> place.size.pageAt(undraggedOffset(place = place, known = known, flungTo = drag.flungTo))

            else -> null
        }
        update(place = place, before = before?.number)
    }

    // If the drag's fling snapped the pane, the offset from before the drag has to snap too, at the size the pane had
    // then. Otherwise the pane stayed where the drag left it.
    private fun undraggedOffset(place: PanePlace, known: PanePlace, flungTo: PanePlace?): Int {
        val snap = flungTo?.takeIf { isSnapping() && it.page != null } ?: return known.offset
        val isSnapped = snap.offset == snap.size.snap(snap.offset) &&
            place.offset == snap.offset.coerceAtMost(place.size.maxOffset)
        return if (isSnapped) snap.size.snap(known.offset) else known.offset
    }

    private suspend fun move(isForward: Boolean, snap: Boolean) {
        if (!scroll.isScrollInProgress && gesture.hasCompletedDrag) settle(place())
        val current = place()
        if (current.page == null) return
        val before = (settled?.takeIf { it.size == current.size } ?: current).page?.number
        scroll.scrollTo(scroll.pageTarget(overlap = overlap(), snap = snap, isForward = isForward))
        // Only now, because an active direct drag on scroll cancels scrollTo and keeps its own turn to report.
        gesture.consume()
        val moved = place()
        if (moved.offset != current.offset) gesture.endGlides()
        update(place = moved, before = before)
    }

    private fun update(place: PanePlace, before: Int?) {
        settled = place
        val info = place.page
        state.page = info
        if (before != null && info != null && before != info.number) onPageTurn(before, info)
    }
}
