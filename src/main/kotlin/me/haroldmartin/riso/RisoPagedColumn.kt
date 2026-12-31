package me.haroldmartin.riso

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.scrollToIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange

/**
 * A list that turns pages instead of scrolling, for any number of items. Each page holds as many whole rows as fit,
 * with any space left over below them, so no row is ever cut in half. A row taller than the list takes several pages.
 * Only the rows on the page are composed. A row that leaves and returns keeps what it holds with `rememberSaveable`,
 * also when its item left [items] for a while. That's saved for every listed item and for up to 100 that left.
 *
 * The page keeps its top row when items change: rows added, removed or moved above it don't shift what's on screen.
 * When the top row is removed, such as a finished item leaving a filtered list, the next row takes its place. When the
 * focused row leaves, focus moves to the row that replaces it.
 *
 * The list fills its space, so it needs a bounded height. In a [RisoScaffold], pass `scrollPanes = false`. Show a
 * [RisoEmptyState] in its place when there are no items.
 *
 * @param T The type of the items.
 * @param items The items, in display order. When they change, pass a new list or a Compose snapshot list.
 * @param itemKey Returns a unique key for an item that stays the same when the item changes or moves. Use a type a
 * `Bundle` can hold, such as a `String` or `Long`, so the list returns to the same item after process recreation.
 * @param modifier The modifier applied to the list and its page buttons.
 * @param state The list's position and page controls. Use a separate one for each list.
 * @param swipeMode How the list responds to vertical swipes.
 * @param keys Whether Page Up and Page Down, and the volume keys, turn pages while focus is inside the list. A volume
 * key that can't turn the page still changes the volume. For keys that work without focus, such as a device's page
 * buttons, use [RisoPageKeys].
 * @param pageButtons Whether to show previous and next page buttons below the list. They keep their space, and appear
 * while there is another page. A list too short or too narrow for them leaves them out.
 * @param onPageTurn Called with the new position each time a turn or [RisoPagedListState.showItem] changes the page,
 * for example to ask the device for a full refresh. It isn't called when the items or the list's size change.
 * @param itemContent Draws one item, at the list's full width.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoPagedColumn(
    items: List<T>,
    itemKey: (T) -> Any,
    modifier: Modifier = Modifier,
    state: RisoPagedListState = rememberRisoPagedListState(),
    swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
    keys: Boolean = true,
    pageButtons: Boolean = true,
    onPageTurn: (RisoListPosition) -> Unit = {},
    itemContent: @Composable (T) -> Unit,
) {
    val keyedItems = rememberKeyedItems(items = items, itemKey = itemKey)
    val pagingKeys = remember { PagingKeys() }
    val isOverflowing by remember(state) { derivedStateOf { state.hasPrevious || state.hasNext } }
    HandleListMoves(state = state, onPageTurn = onPageTurn)
    PagedLayout(
        isOverflowing = remember(state) { { isOverflowing } },
        modifier = modifier
            .onFocusChanged { if (!it.hasFocus && !state.place.isFocusMoving) pagingKeys.clear() }
            .onKeyEvent { event ->
                if (keys) pagingKeys.onKey(event = event, pager = state) else pagingKeys.onRelease(event)
            }
            .focusGroup(),
        onPageButtonsFit = { fits -> state.place.arePageButtonsHiddenForSpace = pageButtons && !fits },
        buttons = if (pageButtons) {
            {
                PageButtons(
                    hasPrevious = state.hasPrevious,
                    hasNext = state.hasNext,
                    onMove = { isForward -> state.turnPage(isForward) },
                )
            }
        } else {
            null
        },
    ) {
        PagedListLayout(
            items = keyedItems,
            state = state,
            modifier = Modifier
                .clipToBounds()
                .listSemantics(state = state, itemCount = keyedItems.size)
                .pageSwipe(mode = swipeMode, state = state),
            itemContent = itemContent,
        )
    }
}

// Hands each move to the layout and waits for it, so moves asked for together each turn a page, in order.
@Composable
private fun HandleListMoves(state: RisoPagedListState, onPageTurn: (RisoListPosition) -> Unit) {
    val currentOnPageTurn by rememberUpdatedState(onPageTurn)
    DisposableEffect(state) {
        state.attach()
        onDispose { state.detach() }
    }
    LaunchedEffect(state) {
        try {
            for (move in state.moves) {
                // An item is often asked for in the same click that adds it. By the end of the frame, the list has it.
                if (move is ListMove.To) withFrameNanos {}
                val request = ListMoveRequest(move)
                state.request = request
                val position = request.result.await()
                state.finishMove(move)
                position?.let(currentOnPageTurn)
            }
        } finally {
            state.request = null
        }
    }
}

// Reports the list the way a lazy list does, counting items rather than pixels. Android offers to scroll only while the
// value leaves room that way, which has to hold between the pages of one tall item too.
private fun Modifier.listSemantics(state: RisoPagedListState, itemCount: Int): Modifier = semantics {
    collectionInfo = CollectionInfo(rowCount = itemCount, columnCount = 1)
    verticalScrollAxisRange = ScrollAxisRange(
        value = { state.position?.scrollValue() ?: 0f },
        maxValue = { state.position?.maxScrollValue() ?: 0f },
    )
    val turn = { isForward: Boolean ->
        state.canTurn(isForward).also { canTurn -> if (canTurn) state.turnPage(isForward) }
    }
    scrollBy { _, y -> y != 0f && turn(y > 0f) }
    pageUp { turn(false) }
    pageDown { turn(true) }
    scrollToIndex { index ->
        val isInList = index in 0 until itemCount
        if (isInList) state.showItem(index)
        isInList
    }
}

private fun RisoListPosition.scrollValue(): Float = if (hasPrevious) maxOf(a = firstIndex, b = 1).toFloat() else 0f

private fun RisoListPosition.maxScrollValue(): Float =
    if (hasNext) maxOf(a = itemCount - 1f, b = scrollValue() + 1f) else scrollValue()
