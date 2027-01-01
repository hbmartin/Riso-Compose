@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

// Where a paged list is and how it got there. Entries updated during measure and placement aren't snapshot state,
// so writing them doesn't schedule another layout.
@Suppress("AvoidVarsExceptWithDelegate")
internal class ListPlace(start: RowPosition) {
    var start: RowPosition = start
        private set

    // The keys of the rows on the page, in order. The first belongs to the start.
    var shownKeys: List<Any> = emptyList()
        private set

    // The rows on the page that are taller than the list, so only a part of one shows at a time.
    var tallKeys: List<Any> = emptyList()
        private set

    // The pages turned to get here, so going back shows the same pages even when the rows would also break differently.
    var steps: List<PageStep> = emptyList()
        private set

    var focusedKey: Any? = null

    var arePageButtonsHiddenForSpace: Boolean = false

    // Whether the focused row is leaving and another is about to take focus. In between, nothing in the list has it.
    var isFocusMoving: Boolean = false

    // Whether the list has shown at least one page since its last reset or detach.
    var hasShown: Boolean = false
        private set

    fun moveTo(position: RowPosition, key: Any? = null) {
        start = position
        shownKeys = listOfNotNull(key)
        tallKeys = emptyList()
        steps = emptyList()
        focusedKey = null
        hasShown = false
    }

    fun settle(turn: ListTurn, keys: List<Any>, tall: List<Any>) {
        start = turn.start
        steps = turn.steps
        shownKeys = keys
        tallKeys = tall
        hasShown = true
    }

    fun resetShown() {
        hasShown = false
    }

    // A backward arrow can ask for a row before the old page even when its focused row is still visible.
    // Other turns start at the first row if focus leaves the page. After removal, start where the row was.
    fun takeNextFocus(keys: List<Any>, isTurned: Boolean, arrowFocusIndex: Int?): List<Any> {
        val focused = focusedKey?.takeIf { arrowFocusIndex != null || it !in keys }
        val turnIndex = arrowFocusIndex ?: 0
        val index = when {
            focused != null -> if (isTurned) turnIndex else shownKeys.indexOf(focused)
            isFocusMoving -> turnIndex
            else -> return emptyList()
        }
        focusedKey = null
        val preferred = index.coerceIn(minimumValue = 0, maximumValue = keys.lastIndex)
        return keys.subList(fromIndex = preferred, toIndex = keys.size) +
            keys.subList(fromIndex = 0, toIndex = preferred).asReversed()
    }
}

internal data class ListTurn(val start: RowPosition, val steps: List<PageStep>)

// Decides which page of the current items to show: first where the page is now that the items may have changed, then
// where a requested move takes it.
internal class ListNavigator(
    private val items: KeyedItems<*>,
    private val place: ListPlace,
    private val pages: RowPages,
) {
    fun current(): ListTurn {
        val old = place.start
        val oldKey = place.shownKeys.firstOrNull()
        val start = when {
            // Nothing has been shown yet, so this is where the caller wants to start.
            oldKey == null && old.offset == 0 -> startShowing(old.index)

            old.index < items.size && (oldKey == null || items.key(old.index) == oldKey) -> pages.settle(old)

            else -> followed(old = old, oldKey = oldKey)
        }
        return ListTurn(start = start, steps = place.steps)
    }

    private fun followed(old: RowPosition, oldKey: Any?): RowPosition {
        val survivor = survivingStart(items = items, shownKeys = place.shownKeys, oldIndex = old.index)
        return if (survivor == null) {
            nearest(old.index)
        } else {
            val (index, key) = survivor
            pages.settle(RowPosition(index = index, offset = if (key == oldKey) old.offset else 0))
        }
    }

    fun move(from: ListTurn, move: ListMove): ListTurn = when (move) {
        ListMove.Forward -> forward(from)
        ListMove.Backward -> backward(from)
        is ListMove.Arrow -> moveFromArrow(from, move)
        is ListMove.To -> ListTurn(start = startShowing(move.index), steps = emptyList())
    }

    // A query or another caller can move the list before it gets to the arrow's request.
    private fun moveFromArrow(from: ListTurn, arrow: ListMove.Arrow): ListTurn = when {
        arrow.from != from.start -> from
        arrow.isForward -> forward(from)
        else -> backward(from)
    }

    private fun forward(from: ListTurn): ListTurn {
        val next = pages.from(from.start).next ?: return from
        val step = PageStep(
            key = items.key(from.start.index),
            offset = from.start.offset,
            rowsBack = next.index - from.start.index,
        )
        return ListTurn(start = next, steps = from.steps + step)
    }

    fun backward(from: ListTurn): ListTurn {
        val remembered = from.steps.lastOrNull()?.let { step -> retrace(step = step, start = from.start) }
        return if (remembered != null) {
            ListTurn(start = remembered, steps = from.steps.dropLast(1))
        } else {
            pages.before(from.start)?.let { ListTurn(start = it, steps = emptyList()) } ?: from
        }
    }

    // A remembered page still counts only if it ends exactly where this one starts.
    private fun retrace(step: PageStep, start: RowPosition): RowPosition? {
        val index = start.index - step.rowsBack
        val isSameRow = index in 0 until items.size && items.key(index) == step.key
        return RowPosition(index = index, offset = step.offset)
            .takeIf { isSameRow && pages.settle(it) == it && pages.from(it).next == start }
    }

    private fun startShowing(index: Int): RowPosition {
        val target = nearest(index)
        val isLast = index < items.size && pages.from(target).next == null
        return if (isLast) lastPage().takeIf { it.index < target.index } ?: target else target
    }

    private fun nearest(index: Int): RowPosition = if (index < items.size) RowPosition(index) else lastPage()

    private fun lastPage(): RowPosition = pages.before(RowPosition(items.size)) ?: RowPosition(0)
}
