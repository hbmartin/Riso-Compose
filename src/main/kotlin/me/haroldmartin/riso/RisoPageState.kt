@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The settled page of a measured pager. Values can change when the content or viewport changes.
 *
 * @property number The current page number, starting at one.
 * @property total The total number of pages, or null while the last page is unknown.
 * @property hasPrevious Whether the pager can move toward the start.
 * @property hasNext Whether the pager can move toward the end.
 */
@Immutable
public data class RisoPageInfo(val number: Int, val total: Int?, val hasPrevious: Boolean, val hasNext: Boolean)

/**
 * A completed user or app navigation to a different page. The pager publishes the destination in
 * [RisoPageState.page] before it delivers the event.
 *
 * @property previousPage The page number before the turn.
 * @property currentPage The page number after the turn.
 * @property pane The affected scaffold pane, or null for a standalone list.
 */
@Immutable
public data class RisoPageTurn(val previousPage: Int, val currentPage: Int, val pane: RisoPane? = null)

/**
 * Observes and controls one pager. Remember a separate instance for each list, or use a pane from
 * [RisoScaffoldPagingState]. Calls must run on the UI thread.
 */
@Stable
public class RisoPageState {
    /** The measured page, or null while there is no visible, measured content. */
    public var page: RisoPageInfo? by mutableStateOf(null)
        internal set

    @Suppress("AvoidVarsExceptWithDelegate")
    private var navigate: ((Boolean) -> Unit)? = null

    /** Requests a turn toward the start. A pager at the start stays on the current page. */
    public fun previousPage() {
        requestPage(isForward = false)
    }

    /** Requests a turn toward the end. A pager at the end stays on the current page. */
    public fun nextPage() {
        requestPage(isForward = true)
    }

    internal fun requestPage(isForward: Boolean) {
        navigate?.invoke(isForward)
    }

    @Suppress("NoCallbacksInFunctions")
    internal fun attach(navigation: (Boolean) -> Unit) {
        check(navigate == null) { "Use a different RisoPageState for each pager." }
        navigate = navigation
    }

    internal fun detach() {
        navigate = null
        page = null
    }
}

internal fun RisoPageInfo?.turnFrom(previousPage: Int?, pane: RisoPane? = null): RisoPageTurn? =
    if (previousPage != null && this != null && previousPage != number) {
        RisoPageTurn(previousPage = previousPage, currentPage = number, pane = pane)
    } else {
        null
    }

/** Holds independent page state and navigation for the panes of one [RisoScaffold]. */
@Stable
public class RisoScaffoldPagingState {
    /** The primary pane's pager. */
    public val primary: RisoPageState = RisoPageState()

    /** The secondary pane's pager, whose page is null while it is hidden. */
    public val secondary: RisoPageState = RisoPageState()
}
