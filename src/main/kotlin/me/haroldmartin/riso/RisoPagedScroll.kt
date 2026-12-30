package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A column that scrolls by pages and shows page buttons, the way a scrolling [RisoScaffold] pane does. Use it for a
 * region of your own that pages, such as one part of a screen whose scaffold has `scrollPanes` off, or the body of a
 * [RisoDialog].
 *
 * It fills the size its [modifier] allows and needs a bounded height. It keeps its own scroll position, across
 * configuration changes too, so wrap it in a `key` to start at the top for different content. For a long list of
 * items, use [RisoPagedColumn] instead, which composes only the rows it shows.
 *
 * @param modifier The modifier applied to the region, page buttons included.
 * @param state Observes the page the region is on and turns pages, for a page indicator or your own controls. Pass it
 * to [RisoPageKeys] to turn pages with the device's page buttons. Use a separate one for each region.
 * @param paging How the region moves by pages. Passing [RisoPaging.Disabled] disables paging keys and snapping, while
 * [pageButtons] stays controlled separately (by default the buttons still appear, and each moves one page without
 * snapping).
 * @param pageButtons Whether to show previous and next page buttons at the bottom end. When the region is tall enough
 * to keep at least [RisoLayoutTokens.minimumTouchTarget] of content above the buttons and wide enough to fit them, it
 * reserves room for them and shows them while its content overflows that remaining space; otherwise it omits them and
 * gives the content the whole region. Pass `false` to put [RisoPageButtons] somewhere else.
 * @param verticalArrangement How the content is arranged when it's shorter than the region.
 * @param onPageTurn Called with the new page each time the user or [state] moves the region to a different page, for
 * example to ask the device for a full refresh. It isn't called when the content or the region's size change.
 * @param content The content, in a column as wide as the region.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPagedScroll(
    modifier: Modifier = Modifier,
    state: RisoPageState = rememberRisoPageState(),
    paging: RisoPaging = RisoPaging(),
    pageButtons: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    onPageTurn: (RisoPageInfo) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val observed = rememberObservedScroll(
        scroll = rememberScrollState(),
        paging = paging,
        state = state,
        onPageTurn = { _, page -> onPageTurn(page) },
    )
    PagedScrollLayout(observed = observed, paging = paging, pageButtons = pageButtons, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize().observedVerticalScroll(observed = observed, paging = paging),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}
