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
import androidx.compose.ui.unit.Dp

@Suppress("CompositionLocalAllowlist")
internal val LocalScaffoldPaneViewport = staticCompositionLocalOf<IntState?> { null }

@Composable
@Suppress("LongParameterList")
internal fun ScaffoldPane(
    pane: RisoPane,
    scroll: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    minimumContentHeight: Dp,
    state: RisoPageState,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    if (scroll) {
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
            minimumContentHeight = minimumContentHeight,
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
        PaneColumn(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}
