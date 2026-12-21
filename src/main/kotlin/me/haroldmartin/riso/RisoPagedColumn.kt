package me.haroldmartin.riso

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import kotlinx.coroutines.yield

/**
 * Displays a bounded list as discrete pages. Each page fits complete rows, with any unused space below them.
 * A row taller than the viewport spans consecutive pages. Only the content needed to find and show a page
 * is composed and measured. Place this in a bounded pane or give it a height.
 *
 * @param T The type of item in the list.
 * @param items The current list of items. Supply a new list when items change.
 * @param itemKey A stable, unique key for each item. Use a saveable key to restore the same item after recreation.
 * @param state The caller-owned page information and navigation. Remember a separate state for each pager.
 * @param modifier The modifier applied to the pager and its controls.
 * @param swipeMode How to respond to vertical swipes in the list.
 * @param volumeKeyPaging Whether the focused list uses volume keys for page turns when it can move.
 * @param onPageTurn Called once after navigation reaches a different page.
 * @param itemContent The content of a single row, measured at the available width.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoPagedColumn(
    items: List<T>,
    itemKey: (T) -> Any,
    state: RisoPageState,
    modifier: Modifier = Modifier,
    swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
    volumeKeyPaging: Boolean = false,
    onPageTurn: (RisoPageTurn) -> Unit = {},
    itemContent: @Composable (T) -> Unit,
) {
    val controller = rememberSaveable(saver = WholeRowPagerLayout.saver) { WholeRowPagerLayout() }
    val callback by rememberUpdatedState(onPageTurn)
    val keys = remember(state, volumeKeyPaging) { ListPageKeys(state, volumeKeyPaging) }
    DisposableEffect(state, controller) {
        state.attach { isForward -> if (state.page != null) controller.moves.trySend(isForward) }
        onDispose { state.detach() }
    }
    LaunchedEffect(state, controller) {
        try {
            for (move in controller.moves) {
                val request = RowPageRequest(isForward = move)
                controller.request = request
                val result = request.result.await()
                // Run application callbacks after placement, even if the request completed synchronously.
                yield()
                result.page.turnFrom(result.from)?.let { callback(it) }
            }
        } finally {
            controller.request = null
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { if (!it.hasFocus) keys.clear() }
            .onKeyEvent(keys::onKey)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        horizontalAlignment = Alignment.End,
    ) {
        WholeRowViewport(
            items = items,
            itemKey = itemKey,
            controller = controller,
            state = state,
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .listPageSemantics(state)
                .pageSwipe(swipeMode, state, controller),
            itemContent = itemContent,
        )
        PageButtons(
            hasPrevious = state.page?.hasPrevious == true,
            hasNext = state.page?.hasNext == true,
            onMove = state::requestPage,
        )
    }
}

private fun Modifier.listPageSemantics(state: RisoPageState): Modifier = semantics {
    verticalScrollAxisRange = ScrollAxisRange(
        value = { ((state.page?.number ?: 1) - 1).toFloat() },
        maxValue = {
            val info = state.page
            when {
                info == null -> 0f
                info.total != null -> (info.total - 1).toFloat()
                info.hasNext -> info.number.toFloat()
                else -> (info.number - 1).toFloat()
            }
        },
    )
    scrollBy { _, y ->
        val isMovable = if (y > 0f) state.page?.hasNext == true else state.page?.hasPrevious == true
        if (y != 0f && isMovable) {
            state.requestPage(isForward = y > 0f)
            true
        } else {
            false
        }
    }
}
