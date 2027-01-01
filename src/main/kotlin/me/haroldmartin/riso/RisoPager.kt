package me.haroldmartin.riso

import androidx.compose.runtime.Stable

/**
 * Content that moves by whole pages: a [RisoPagedColumn] through its [RisoPagedListState], or a [RisoScaffold] pane, a
 * [RisoPagedScroll] or a [Modifier.risoVerticalScroll][risoVerticalScroll] through its [RisoPageState]. Use it to turn
 * pages from your own controls or pass it to [RisoPageButtons] for the standard ones. Dedicated page keys work
 * automatically. Use [RisoPageKeys] to choose a specific target for unhandled keys.
 */
@Stable
public sealed interface RisoPager {
    /** Whether there is a page toward the start. */
    public val hasPrevious: Boolean

    /** Whether there is a page toward the end. */
    public val hasNext: Boolean

    /** Turns one page toward the start. Does nothing on the first page, or while the content isn't on screen. */
    public fun previousPage()

    /** Turns one page toward the end. Does nothing on the last page, or while the content isn't on screen. */
    public fun nextPage()
}

internal fun RisoPager.canTurn(isForward: Boolean): Boolean = if (isForward) hasNext else hasPrevious

internal fun RisoPager.turnPage(isForward: Boolean) {
    if (isForward) nextPage() else previousPage()
}
