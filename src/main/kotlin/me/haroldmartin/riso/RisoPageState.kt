@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Where a scrolling [RisoScaffold] pane is. The numbers can change when the pane's content or size does. Between two
 * page boundaries, as when [RisoPaging.snap] is off, this is the page the top of the pane is in.
 *
 * @property number The current page, starting at one.
 * @property total How many pages the content fills.
 * @property hasPrevious Whether the pane can move toward the start.
 * @property hasNext Whether the pane can move toward the end.
 */
@Immutable
public data class RisoPageInfo(val number: Int, val total: Int, val hasPrevious: Boolean, val hasNext: Boolean)

/**
 * A move that ended on a different page of a [RisoScaffold] pane.
 *
 * @property pane The pane that moved.
 * @property previousPage The page number before the turn.
 * @property currentPage The page number after the turn.
 */
@Immutable
public data class RisoPageTurn(val pane: RisoPane, val previousPage: Int, val currentPage: Int)

/**
 * Observes and controls one scrolling pane of a [RisoScaffold]. Get it from a [RisoScaffoldPagingState]. Calls must run
 * on the UI thread.
 */
@Stable
public class RisoPageState internal constructor() : RisoPager {
    /**
     * The pane's current page, or `null` while the pane is hidden, not laid out yet, or scrolling itself because the
     * scaffold's `scrollPanes` is `false`.
     */
    public var page: RisoPageInfo? by mutableStateOf(null)
        internal set

    override val hasPrevious: Boolean get() = page?.hasPrevious == true

    override val hasNext: Boolean get() = page?.hasNext == true

    @Suppress("AvoidVarsExceptWithDelegate")
    private var navigate: ((Boolean) -> Unit)? = null

    override fun previousPage() {
        navigate?.invoke(false)
    }

    override fun nextPage() {
        navigate?.invoke(true)
    }

    @Suppress("NoCallbacksInFunctions")
    internal fun attach(navigation: (Boolean) -> Unit) {
        check(navigate == null) { "Use a different RisoScaffoldPagingState for each RisoScaffold." }
        navigate = navigation
    }

    internal fun detach() {
        navigate = null
        page = null
    }
}

/**
 * Observes and controls the scrolling panes of one [RisoScaffold], each on its own. Create it with
 * [rememberRisoScaffoldPagingState].
 */
@Stable
public class RisoScaffoldPagingState {
    /** The primary pane's page. */
    public val primary: RisoPageState = RisoPageState()

    /** The secondary pane's page. */
    public val secondary: RisoPageState = RisoPageState()
}

/**
 * Remembers a [RisoScaffoldPagingState]. The scaffold keeps each pane's scroll position itself, across configuration
 * changes too.
 *
 * @return The remembered state.
 */
@Composable
@Suppress("FunctionNameMaxLength")
public fun rememberRisoScaffoldPagingState(): RisoScaffoldPagingState = remember { RisoScaffoldPagingState() }
