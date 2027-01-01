package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent

/**
 * The previous and next page buttons that Riso's paged containers show, for a place of your own, such as a bar that
 * also shows the page number. Turn the container's own buttons off with its `pageButtons` parameter.
 *
 * Each button is disabled while there is no page that way, and both keep their place. A [RisoPageState] knows its
 * pages once its region is laid out, so both buttons are disabled in the first frame, as they are while the region is
 * hidden.
 *
 * @param pager What the buttons turn the pages of: a [RisoPagedListState] or a [RisoPageState].
 * @param modifier The modifier applied to the row of buttons.
 * @param keys Whether dedicated page keys turn pages. Volume paging also requires [RisoPaging.volumeKeys].
 * This overrides only [RisoPaging.keys] in the theme.
 */
@Composable
public fun RisoPageButtons(pager: RisoPager, modifier: Modifier = Modifier, keys: Boolean = RisoTheme.paging.keys) {
    val target = rememberPageTarget(pager, RisoTheme.paging.copy(keys = keys), isAutomatic = false)
    PageButtons(
        hasPrevious = pager.hasPrevious,
        hasNext = pager.hasNext,
        onMove = pager::turnPage,
        modifier = modifier.onKeyEvent(target::focused),
    )
}
