package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.IntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged

@Suppress("CompositionLocalAllowlist")
internal val LocalScaffoldPaneViewport = staticCompositionLocalOf<IntState?> { null }

@Composable
@Suppress("LongParameterList")
internal fun ScaffoldPane(
    pane: RisoPane,
    scroll: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    editing: ScaffoldEditing,
    state: RisoPageState,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    val area = if (pane == RisoPane.Primary) ScaffoldArea.PrimaryPane else ScaffoldArea.SecondaryPane
    val inPane = Modifier.scaffoldFocus(focus = editing.focus, area = area)
    if (scroll) {
        // A pane keeps a touch target of content above its page buttons. With the keyboard open, the pane that is
        // being edited keeps the editing height instead, so only that pane gives up its page buttons for it. The
        // focus is looked up last, so that it moving changes nothing while the keyboard is closed.
        val touchTarget = RisoTheme.layout.minimumTouchTarget
        val isEdited = editing.editorHeight > touchTarget && editing.focus.area == area
        val viewport = remember { mutableIntStateOf(0) }
        val observed = rememberObservedScroll(
            scroll = rememberScrollState(),
            paging = paging,
            state = state,
            onPageTurn = { previousPage, page ->
                onPageTurn(RisoPageTurn(pane = pane, previousPage = previousPage, currentPage = page.number))
            },
        )
        PagedScrollLayout(
            observed = observed,
            paging = paging,
            pageButtons = pageButtons,
            modifier = inPane,
            minimumContentHeight = if (isEdited) editing.editorHeight else touchTarget,
        ) {
            CompositionLocalProvider(LocalScaffoldPaneViewport provides viewport) {
                PaneColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { viewport.intValue = it.height }
                        .observedVerticalScroll(observed = observed, paging = paging),
                    content = content,
                )
            }
        }
    } else {
        PaneColumn(modifier = inPane.fillMaxSize(), content = content)
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}
