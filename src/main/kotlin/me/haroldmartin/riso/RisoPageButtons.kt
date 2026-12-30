package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent

/**
 * The previous and next page buttons that Riso's paged containers show, for a place of your own, such as a bar that
 * also shows the page number. Turn the container's own buttons off with its `pageButtons` parameter.
 *
 * Each button is disabled while there is no page that way, and both keep their place. A [RisoPageState] publishes its
 * page after the first frame, so buttons paired with one start disabled until layout settles (built-in container page
 * buttons avoid that redraw by measuring inline). When [keys] is `true`, Page Up, Page Down and the volume keys turn
 * pages while one of the buttons has focus.
 *
 * @param pager What the buttons turn the pages of: a [RisoPagedListState] or a [RisoPageState].
 * @param modifier The modifier applied to the row of buttons.
 * @param keys Whether Page Up, Page Down and the volume keys turn pages while one of the buttons has focus. Pass
 * `false` when another control or modal owns page keys.
 */
@Composable
public fun RisoPageButtons(pager: RisoPager, modifier: Modifier = Modifier, keys: Boolean = true) {
    val pagingKeys = remember { PagingKeys() }
    PageButtons(
        hasPrevious = pager.hasPrevious,
        hasNext = pager.hasNext,
        onMove = pager::turnPage,
        modifier = modifier
            .onFocusChanged { if (!it.hasFocus) pagingKeys.clear() }
            .onKeyEvent { event ->
                if (keys) pagingKeys.onKey(event = event, pager = pager) else pagingKeys.onRelease(event)
            },
    )
}
