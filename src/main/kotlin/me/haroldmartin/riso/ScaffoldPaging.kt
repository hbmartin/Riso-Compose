@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch

// Publishes a scrolling pane's page to its state, and turns the pane's pages for it.
@Composable
internal fun observeScaffoldPaging(
    scroll: ScrollState,
    paging: RisoPaging,
    state: RisoPageState,
    pane: RisoPane,
    onPageTurn: (RisoPageTurn) -> Unit,
): ScaffoldPageObservation {
    val scope = rememberCoroutineScope()
    val overlap by rememberUpdatedState(paging.overlapPx())
    val isSnapping by rememberUpdatedState(paging.snap)
    val currentOnPageTurn by rememberUpdatedState(onPageTurn)
    val observation = remember(scroll, state, pane) {
        ScaffoldPageObservation(
            scroll = scroll,
            state = state,
            pane = pane,
            overlap = { overlap },
            isSnapping = { isSnapping },
            onPageTurn = { turn -> currentOnPageTurn(turn) },
        )
    }

    DisposableEffect(observation) {
        state.attach { isForward -> scope.launch { observation.move(isForward = isForward, snap = isSnapping) } }
        onDispose { state.detach() }
    }
    LaunchedEffect(observation) {
        // Skip the positions a scroll or a drag passes through, so an indicator changes once per move.
        snapshotFlow { if (scroll.isScrollInProgress || observation.gesture.isActive) null else observation.place() }
            .collect { place -> if (place != null) observation.settle(place) }
    }
    return observation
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

internal class ScaffoldPageObservation(
    private val scroll: ScrollState,
    private val state: RisoPageState,
    private val pane: RisoPane,
    private val overlap: () -> Int,
    private val isSnapping: () -> Boolean,
    private val onPageTurn: (RisoPageTurn) -> Unit,
) {
    val gesture = PaneGesture(place = ::place, isSnapping = isSnapping)

    @Suppress("AvoidVarsExceptWithDelegate")
    private var settled: PanePlace? = null

    fun place(): PanePlace = PanePlace(
        offset = scroll.value,
        size = PaneSize(maxOffset = scroll.maxValue, viewport = scroll.viewportSize, overlap = overlap()),
    )

    // Catches every scroll but a move: a drag's, also a cancelled one's, a mouse wheel's or an accessibility service's.
    // When the content or the pane changed size, that's what changed the page.
    fun settle(place: PanePlace) {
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

    suspend fun move(isForward: Boolean, snap: Boolean) {
        if (gesture.isDragging) return
        if (!scroll.isScrollInProgress && gesture.hasCompletedDrag) settle(place())
        val current = place()
        val before = (settled?.takeIf { it.size == current.size } ?: current).page?.number
        scroll.scrollTo(scroll.pageTarget(overlap = overlap(), snap = snap, isForward = isForward))
        // Only now, because a drag that holds the pane cancels the scroll, and still has its own turn to report.
        gesture.consume()
        val moved = place()
        if (moved.offset != current.offset) gesture.endGlides()
        update(place = moved, before = before)
    }

    private fun update(place: PanePlace, before: Int?) {
        settled = place
        val info = place.page
        state.page = info
        if (before != null && info != null && before != info.number) {
            onPageTurn(RisoPageTurn(pane = pane, previousPage = before, currentPage = info.number))
        }
    }
}
