@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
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
            onPageTurn = { turn -> currentOnPageTurn(turn) },
        )
    }

    DisposableEffect(observation) {
        state.attach { isForward -> scope.launch { observation.move(isForward = isForward, snap = isSnapping) } }
        onDispose { state.detach() }
    }
    LaunchedEffect(observation) {
        // Skip the positions a scroll passes through, so an indicator changes once per move.
        snapshotFlow { if (scroll.isScrollInProgress) null else observation.place() }
            .collect { place -> if (place != null) observation.settle(place) }
    }
    LaunchedEffect(observation) {
        scroll.interactionSource.interactions.collectLatest { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    observation.startDrag()
                }

                is DragInteraction.Stop -> {
                    // The drag releases its scroll mutation before the fling takes it over.
                    withFrameNanos { }
                    snapshotFlow { scroll.isScrollInProgress }.first { !it }
                    observation.finishDrag()
                }

                is DragInteraction.Cancel -> {
                    observation.cancelDrag()
                }
            }
        }
    }
    return observation
}

// Where a pane is, and the sizes that decide its pages.
internal data class PanePlace(val page: RisoPageInfo?, val size: PaneSize)

internal data class PaneSize(val content: Int, val viewport: Int, val overlap: Int)

internal class ScaffoldPageObservation(
    private val scroll: ScrollState,
    private val state: RisoPageState,
    private val pane: RisoPane,
    private val overlap: () -> Int,
    private val onPageTurn: (RisoPageTurn) -> Unit,
) {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var dragFrom: Int? = null

    @Suppress("AvoidVarsExceptWithDelegate")
    private var settled: PanePlace? = null

    fun place(): PanePlace {
        val overlap = overlap()
        return PanePlace(
            page = scroll.pageInfo(overlap),
            size = PaneSize(content = scroll.maxValue, viewport = scroll.viewportSize, overlap = overlap),
        )
    }

    // Catches the scrolls that no drag or move reports, such as a mouse wheel's or an accessibility service's. When the
    // content or the pane changed size, that's what changed the page.
    fun settle(place: PanePlace) {
        if (place.page == null && place.size.viewport != 0) return
        val isScrolled = dragFrom == null && place.size == settled?.size
        update(place = place, before = if (isScrolled) settled?.page?.number else null)
    }

    fun startDrag() {
        dragFrom = (state.page ?: place().page)?.number
    }

    fun cancelDrag() {
        dragFrom = null
    }

    fun finishDrag() {
        publish(before = dragFrom)
    }

    suspend fun move(isForward: Boolean, snap: Boolean) {
        val before = place().page?.number
        scroll.scrollTo(scroll.pageTarget(overlap = overlap(), snap = snap, isForward = isForward))
        publish(before = before)
    }

    private fun publish(before: Int?) {
        dragFrom = null
        update(place = place(), before = before)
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

internal fun ScrollState.pageInfo(overlap: Int): RisoPageInfo? {
    val max = maxValue
    val viewport = viewportSize
    if (viewport <= 0 || max == Int.MAX_VALUE) return null
    val step = pageStep(viewport = viewport, overlap = overlap)
    val total = 1 + ((max.toLong() + step - 1) / step).toInt()
    val offset = value
    val number = if (offset >= max) total else offset / step + 1
    return RisoPageInfo(number = number, total = total, hasPrevious = offset > 0, hasNext = offset < max)
}
