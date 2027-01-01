package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import kotlin.math.roundToInt

// Composes and measures the rows of one page, plus the row that didn't fit. A turn also reaches the page it goes to,
// and a drag the page it uncovers. Nothing else in the list is touched, however long it is.
@Composable
internal fun <T> PagedListLayout(
    items: KeyedItems<T>,
    state: RisoPagedListState,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit,
) {
    val contents = rememberRowContents(items = items, place = state.place, itemContent = itemContent)
    SubcomposeLayout(modifier = modifier) { constraints ->
        require(constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
            "RisoPagedColumn needs a bounded size. In a RisoScaffold, pass scrollPanes = false."
        }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        if (items.size == 0 || width == 0 || height == 0) {
            state.settleEmpty(isListEmpty = items.size == 0)
            layout(width = width, height = height) {
                contents.retain(emptySet())
                state.request?.run { result.complete(null) }
            }
        } else {
            layoutPage(items = items, state = state, contents = contents, width = width, height = height)
        }
    }
}

private fun <T> SubcomposeMeasureScope.layoutPage(
    items: KeyedItems<T>,
    state: RisoPagedListState,
    contents: RowContents<T>,
    width: Int,
    height: Int,
): MeasureResult {
    val rows = MeasuredRows(scope = this, width = width, items = items, contents = contents)
    val pages = RowPages(count = items.size, viewport = height, height = rows::height)
    val navigator = ListNavigator(items = items, place = state.place, pages = pages)
    val request = state.request?.takeUnless { it.result.isCompleted }
    val current = navigator.current()
    val move = request?.move
    val turn = if (move == null) current else navigator.move(from = current, move = move)
    val page = pages.from(turn.start)
    val drag = state.dragOffset.roundToInt().coerceIn(minimumValue = -height, maximumValue = height)
    // The page a drag uncovers, moving in from below or above.
    val uncovered = when {
        drag < 0 -> page.next
        drag > 0 -> navigator.backward(turn).start.takeIf { it != turn.start }
        else -> null
    }?.let(pages::from)
    val isTurned = turn.start != current.start
    // An earlier page can overlap the old one. Focus the closest earlier result, or keep focus on another slice of it.
    val arrowFocusIndex = if (move is ListMove.Arrow && !move.isForward && page.start.index < current.start.index) {
        minOf(a = page.end, b = current.start.index) - page.start.index - 1
    } else {
        null
    }
    val position = page.toPosition(itemCount = items.size)
    // Publish during measure so PagedLayout can subcompose PageButtons with the settled enabled state on frame 1.
    state.position = position
    return layout(width = width, height = height) {
        rows.place(page = page, top = drag, placement = this)
        if (uncovered != null) {
            rows.place(
                page = uncovered,
                top = if (drag < 0) drag + height else drag - height,
                placement = this,
                besides = page,
            )
        }
        val shown = page.start.index until page.end
        val keys = shown.map(items::key)
        val nextFocus = state.place.takeNextFocus(
            keys = keys,
            isTurned = isTurned,
            arrowFocusIndex = arrowFocusIndex,
        )
        if (nextFocus.isNotEmpty()) contents.moveFocus(nextFocus)
        state.place.settle(
            turn = turn,
            keys = keys,
            tall = shown.filter { rows.height(it) > height }.map(items::key),
        )
        contents.retain(rows.measuredKeys())
        request?.run { result.complete(position.takeIf { isTurned }) }
    }
}

private fun RowPage.toPosition(itemCount: Int): RisoListPosition = RisoListPosition(
    firstIndex = start.index,
    lastIndex = end - 1,
    itemCount = itemCount,
    hasPrevious = start.index > 0 || start.offset > 0,
    hasNext = next != null,
)

// An emptied list starts over. One that hasn't shown any items yet keeps its place, so a list restored before its
// items load still returns to it.
private fun RisoPagedListState.settleEmpty(isListEmpty: Boolean) {
    if (isListEmpty && place.hasShown) place.moveTo(RowPosition(0))
    position = null
}
