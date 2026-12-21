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
    val currentCallback by rememberUpdatedState(onPageTurn)
    val observation = remember(scroll, state, pane) {
        ScaffoldPageObservation(
            scroll = scroll,
            state = state,
            pane = pane,
            overlap = { overlap },
            onPageTurn = { currentCallback(it) },
        )
    }

    DisposableEffect(observation) {
        state.attach { isForward -> scope.launch { observation.move(isForward, overlap, isSnapping) } }
        onDispose { state.detach() }
    }
    LaunchedEffect(observation) {
        snapshotFlow { if (scroll.isScrollInProgress) null else observation.pageInfo() }
            .collect { info -> if (info != null || scroll.viewportSize == 0) state.page = info }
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

internal class ScaffoldPageObservation(
    private val scroll: ScrollState,
    private val state: RisoPageState,
    private val pane: RisoPane,
    private val overlap: () -> Int,
    private val onPageTurn: (RisoPageTurn) -> Unit,
) {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var dragFrom: Int? = null

    fun pageInfo(): RisoPageInfo? = scroll.pageInfo(overlap())

    fun startDrag() {
        dragFrom = state.page?.number ?: pageInfo()?.number
    }

    fun cancelDrag() {
        dragFrom = null
    }

    fun finishDrag() {
        val before = dragFrom
        dragFrom = null
        publish(before)
    }

    suspend fun move(isForward: Boolean, overlap: Int, snap: Boolean) {
        val before = pageInfo()?.number
        dragFrom = null
        scroll.scrollTo(scroll.pageTarget(overlap = overlap, snap = snap, isForward = isForward))
        publish(before)
    }

    private fun publish(before: Int?) {
        val info = pageInfo()
        state.page = info
        info.turnFrom(previousPage = before, pane = pane)?.let(onPageTurn)
    }
}

internal fun ScrollState.pageInfo(overlap: Int): RisoPageInfo? {
    val max = maxValue
    val viewport = viewportSize
    if (viewport <= 0 || max == Int.MAX_VALUE) return null
    val step = pageStep(viewport = viewport, overlap = overlap)
    val total = (1 + (max.toLong() + step - 1) / step).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val offset = value
    val number = if (offset >= max) total else offset / step + 1
    return RisoPageInfo(number = number, total = total, hasPrevious = offset > 0, hasNext = offset < max)
}

internal suspend fun ScrollState.movePage(
    isForward: Boolean,
    overlap: Int,
    snap: Boolean,
    observation: ScaffoldPageObservation?,
) {
    if (observation != null) {
        observation.move(isForward = isForward, overlap = overlap, snap = snap)
    } else {
        scrollTo(pageTarget(overlap = overlap, snap = snap, isForward = isForward))
    }
}
