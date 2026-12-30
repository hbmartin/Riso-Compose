package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * Scrolls vertically by pages, the way Riso's own scrolling containers do. Use it in place of `verticalScroll` for
 * content you scroll yourself, such as a form in a [RisoPickerDialog] pane or a [RisoScaffold] pane when
 * `scrollPanes` is `false`.
 *
 * Like `verticalScroll`, this modifier requires a bounded height: pass `scrollPanes = false` in [RisoScaffold], or give
 * a nested scroll an explicit bounded height (such as `Modifier.height(...)`). Unlike `verticalScroll`, this is a
 * `@Composable` modifier factory, so it reads the theme and density at its call site. For read-only content with no
 * focusable children, apply `.focusable()` after `risoVerticalScroll` so paging keys reach it.
 *
 * [paging] decides how keys, swipes and flings move the content. By default vertical swipes keep the page still and
 * turn one page on release; pass [RisoPageSwipeMode.FollowFinger] in [paging] to follow the finger and snap on release,
 * or [RisoPageSwipeMode.PassThrough] to leave vertical swipes to the surrounding UI. There is no overscroll effect,
 * since an e-ink display can't animate one. Inside another paged scroll—such as the picker body, or a scrolling
 * scaffold pane when this content has a bounded height—a paging key, swipe, or fling that can't move this content any
 * further passes on to the enclosing one.
 *
 * Lazy lists don't page: a `LazyColumn` keeps Compose's standard scrolling. This modifier handles paging keys only
 * while focus is inside its subtree. Pass a [pageState] to read the page it's on, to turn its pages from your own
 * controls or from [RisoPageButtons], and to turn them with a device's page buttons through [RisoPageKeys], which
 * needs no focus. [RisoPagedScroll] does all of that for a plain column.
 *
 * @param state The scroll position, usually from `rememberScrollState()`.
 * @param enabled Whether touch and key scrolling are enabled. A [pageState] turns pages either way.
 * @param paging How the content moves by pages.
 * @param pageState Observes the page the content is on and turns its pages, or `null` for neither. Use a separate one
 * for each scroll.
 */
@Composable
public fun Modifier.risoVerticalScroll(
    state: ScrollState,
    enabled: Boolean = true,
    paging: RisoPaging = RisoPaging(),
    pageState: RisoPageState? = null,
): Modifier = if (pageState == null) {
    pagedVerticalScroll(state = state, paging = paging, enabled = enabled)
} else {
    val observed = rememberObservedScroll(scroll = state, paging = paging, state = pageState, onPageTurn = { _, _ -> })
    forgetKeysWithoutFocus(observed).observedVerticalScroll(observed = observed, paging = paging, enabled = enabled)
}

// FlowRow leaves out the rows that don't fit a bounded height, so scroll within that height instead. A scroll container
// can't take an unbounded height, as inside a scrolling pane, so there it gets a finite one it never fills: it is then
// exactly as tall as its content and has nothing to scroll.
@Composable
internal fun Modifier.scrollWithinBoundedHeight(state: ScrollState, paging: RisoPaging): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.withFiniteHeight())
        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
    .pagedVerticalScroll(state = state, paging = paging)

// An unbounded height made finite: the largest height these constraints can hold. Content measured with it is as tall
// as it needs, like with an unbounded height, but a scroll container inside it can still measure.
internal fun Constraints.withFiniteHeight(): Constraints = if (hasBoundedHeight) {
    this
} else {
    Constraints.fitPrioritizingWidth(
        minWidth = minWidth,
        maxWidth = maxWidth,
        minHeight = minHeight,
        maxHeight = Constraints.Infinity - 1,
    )
}
