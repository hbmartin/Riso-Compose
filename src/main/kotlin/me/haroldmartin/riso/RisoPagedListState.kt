@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel

/**
 * The items a [RisoPagedColumn] shows. Indexes start at zero, so an indicator such as "41–52 of 3,000" adds one to
 * [firstIndex] and [lastIndex].
 *
 * A list has no page numbers: pages follow the rows' heights, so numbering them would mean measuring every row above.
 *
 * @property firstIndex The index of the first item on the page.
 * @property lastIndex The index of the last item on the page. It equals [firstIndex] when an item fills the page.
 * @property itemCount The number of items in the list.
 * @property hasPrevious Whether there is a page toward the start.
 * @property hasNext Whether there is a page toward the end.
 */
@Immutable
public data class RisoListPosition(
    val firstIndex: Int,
    val lastIndex: Int,
    val itemCount: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

/**
 * Observes and controls one [RisoPagedColumn]. Create it with [rememberRisoPagedListState], which also restores the
 * page after a rotation or when the app returns. Keep it above a pane or tab that can leave the screen to keep the
 * reader's place there. Calls must run on the UI thread.
 *
 * @param initialIndex The item the list starts at.
 * @throws IllegalArgumentException If [initialIndex] is negative.
 */
@Stable
public class RisoPagedListState(initialIndex: Int = 0) : RisoPager {
    init {
        requireItemIndex(initialIndex)
    }

    /** The items on the page, or `null` while the list is empty or off screen. */
    public var position: RisoListPosition? by mutableStateOf(null)
        internal set

    override val hasPrevious: Boolean get() = position?.hasPrevious == true

    override val hasNext: Boolean get() = position?.hasNext == true

    internal val place: ListPlace = ListPlace(start = RowPosition(initialIndex))
    internal val moves: Channel<ListMove> = Channel(Channel.UNLIMITED)
    internal var request: ListMoveRequest? by mutableStateOf(null)

    @Suppress("AvoidVarsExceptWithDelegate")
    private var pendingArrow: ListMove.Arrow? = null

    @Suppress("AvoidVarsExceptWithDelegate")
    internal var dragOffset: Float by mutableFloatStateOf(0f)

    @Suppress("AvoidVarsExceptWithDelegate")
    private var isAttached = false

    override fun previousPage() {
        if (position != null) moves.trySend(ListMove.Backward)
    }

    override fun nextPage() {
        if (position != null) moves.trySend(ListMove.Forward)
    }

    // Several key events can see the same focused row before the layout places the requested page.
    internal fun turnFromArrow(isForward: Boolean): Boolean {
        if (pendingArrow != null) return true
        val move = ListMove.Arrow(from = place.start, isForward = isForward)
        val isQueued = moves.trySend(move).isSuccess
        if (isQueued) pendingArrow = move
        return isQueued
    }

    internal fun finishMove(move: ListMove) {
        if (pendingArrow === move) pendingArrow = null
    }

    /**
     * Shows the page that starts at an item. An item too near the end to fill a page shows on the last full page.
     * While the list is off screen or empty, this sets where it starts once it has items.
     *
     * @param index The item's index. An index past the end shows the last page.
     * @throws IllegalArgumentException If [index] is negative.
     */
    public fun showItem(index: Int) {
        requireItemIndex(index)
        if (position != null) moves.trySend(ListMove.To(index)) else place.moveTo(RowPosition(index))
    }

    internal fun attach() {
        check(!isAttached) { "Use a different RisoPagedListState for each RisoPagedColumn." }
        isAttached = true
    }

    internal fun detach() {
        isAttached = false
        position = null
        pendingArrow = null
        place.resetShown()
        // Moves asked for before the list left mustn't turn its pages when it returns.
        generateSequence { moves.tryReceive().getOrNull() }.forEach { _ -> }
    }

    /** Creates and saves list states. */
    public companion object {
        /**
         * Saves the first item on the page, by its key if a `Bundle` can hold it and by its index otherwise. Use it
         * with `rememberSaveable` when [rememberRisoPagedListState] doesn't fit.
         */
        public val Saver: Saver<RisoPagedListState, *> = listSaver<RisoPagedListState, Any>(
            save = { state ->
                val start = state.place.start
                val key = state.place.shownKeys.firstOrNull()?.takeIf { canBeSaved(it) }
                listOfNotNull(start.index, start.offset, key)
            },
            restore = { saved ->
                RisoPagedListState().apply {
                    place.moveTo(
                        position = RowPosition(
                            index = saved.getOrNull(0) as? Int ?: 0,
                            offset = saved.getOrNull(1) as? Int ?: 0,
                        ),
                        key = saved.getOrNull(2),
                    )
                }
            },
        )
    }
}

/**
 * Remembers a [RisoPagedListState] that keeps its place across configuration changes and process recreation.
 *
 * @param initialIndex The item the list starts at the first time.
 * @return The remembered state.
 */
@Composable
public fun rememberRisoPagedListState(initialIndex: Int = 0): RisoPagedListState =
    rememberSaveable(saver = RisoPagedListState.Saver) { RisoPagedListState(initialIndex) }

private fun requireItemIndex(index: Int) {
    require(index >= 0) { "An item index can't be negative." }
}

internal sealed interface ListMove {
    data object Forward : ListMove

    data object Backward : ListMove

    data class Arrow(val from: RowPosition, val isForward: Boolean) : ListMove

    data class To(val index: Int) : ListMove
}

// A move waiting for the next layout, which is the first to know the rows' heights. The result is null when the move
// didn't change the page.
internal data class ListMoveRequest(
    val move: ListMove,
    val result: CompletableDeferred<RisoListPosition?> = CompletableDeferred(),
)
