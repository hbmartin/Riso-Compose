package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent

/**
 * The previous and next page buttons that Riso's paged containers show, for a place of your own, such as a bar that
 * also shows the page number. Turn the container's own buttons off with its `pageButtons` parameter.
 *
 * Each button is disabled while there is no page that way, and both keep their place. Page Up, Page Down and the
 * volume keys turn pages while one of the buttons has focus.
 *
 * @param pager What the buttons turn the pages of: a [RisoPagedListState] or a [RisoPageState].
 * @param modifier The modifier applied to the row of buttons.
 * @param keys Whether paging keys turn pages while a button has focus. This is independent of the container's key
 * handling and [RisoPageKeys]. Turning it off still consumes the release of a key that already turned a page.
 */
@Composable
public fun RisoPageButtons(pager: RisoPager, modifier: Modifier = Modifier, keys: Boolean = true) {
    val pagingKeys = remember { PagingKeys() }
    PageButtons(
        hasPrevious = pager.hasPrevious,
        hasNext = pager.hasNext,
        onMove = pager::turnPage,
        modifier = modifier
            .clearPagingKeysOnBlur(pagingKeys)
            .onKeyEvent { event ->
                if (keys) pagingKeys.onKey(event = event, pager = pager) else pagingKeys.onRelease(event)
            },
    )
}
