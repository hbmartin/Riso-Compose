package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import kotlinx.coroutines.launch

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
 * @param keys Whether Page Up and Page Down, and the volume keys, turn pages while one of the buttons has focus. The
 * buttons themselves turn pages either way. When false, the volume keys pass through, and Page Up and Page Down move
 * focus as the up and down arrow keys do, which is Compose's default. Switching off during a press that turned a page
 * still consumes that press's repeats and release.
 */
@Composable
public fun RisoPageButtons(pager: RisoPager, modifier: Modifier = Modifier, keys: Boolean = true) {
    val pagingKeys = remember { PagingKeys() }
    val scope = rememberCoroutineScope()
    var hasButtonFocus by remember { mutableStateOf(false) }
    PageButtons(
        hasPrevious = pager.hasPrevious,
        hasNext = pager.hasNext,
        onMove = pager::turnPage,
        modifier = modifier
            .onFocusChanged { focus ->
                hasButtonFocus = focus.hasFocus
                if (!focus.hasFocus) {
                    // The focused button can disable itself on a turn. Give the other button time to take focus.
                    scope.launch { withFrameNanos { if (!hasButtonFocus) pagingKeys.clear() } }
                }
            }
            .onKeyEvent { event ->
                if (keys) pagingKeys.onKey(event = event, pager = pager) else pagingKeys.onKeyWhileDisabled(event)
            },
    )
}
