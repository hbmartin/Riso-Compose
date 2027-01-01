package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal fun rememberScrollTarget(
    state: ScrollState,
    handler: PageKeyHandler,
    paging: RisoPaging,
    overlap: Int,
    automatic: Boolean,
): PageTarget {
    val pager = remember(state, handler, overlap, paging.snap) {
        ScrollPager(state = state, handler = handler, overlap = overlap, isSnapping = paging.snap)
    }
    return rememberPageTarget(pager, paging, isAutomatic = automatic)
}

internal class ScrollPager(
    private val state: ScrollState,
    private val handler: PageKeyHandler,
    private val overlap: Int,
    private val isSnapping: Boolean,
) : RisoPager {
    override val hasPrevious: Boolean get() = state.canScrollBackward
    override val hasNext: Boolean get() = state.canScrollForward

    override fun previousPage() = handler.turn(isForward = false, overlap = overlap, snap = isSnapping)

    override fun nextPage() = handler.turn(isForward = true, overlap = overlap, snap = isSnapping)
}

// Where moving one page forward or back lands.
internal fun ScrollState.pageTarget(overlap: Int, snap: Boolean, isForward: Boolean): Int = keyTarget(
    value = value,
    max = maxValue,
    step = pageStep(viewport = viewportSize, overlap = overlap),
    isForward = isForward,
    snap = snap,
)
