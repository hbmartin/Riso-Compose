package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

@Composable
@Suppress("LongParameterList")
internal fun ScaffoldPane(
    pane: RisoPane,
    scroll: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    state: RisoPageState,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    if (scroll) {
        PagedPane(
            pane = pane,
            paging = paging,
            pageButtons = pageButtons,
            state = state,
            onPageTurn = onPageTurn,
            content = content,
        )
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

@Composable
@Suppress("LongParameterList")
private fun PagedPane(
    pane: RisoPane,
    paging: RisoPaging,
    pageButtons: Boolean,
    state: RisoPageState,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val observation = observeScaffoldPaging(
        scroll = scrollState,
        paging = paging,
        state = state,
        pane = pane,
        onPageTurn = onPageTurn,
    )
    val keyHandler = remember(scrollState, scope, observation) {
        PageKeyHandler(state = scrollState, scope = scope, observation = observation)
    }
    val isOverflowing by remember(scrollState) { derivedStateOf { scrollState.maxValue > 0 } }
    PagedLayout(
        isOverflowing = remember(scrollState) { { isOverflowing } },
        modifier = Modifier.onFocusChanged { if (!it.hasFocus) keyHandler.clearMovingKeys() },
        buttons = if (pageButtons) {
            {
                PageButtons(
                    hasPrevious = scrollState.canScrollBackward,
                    hasNext = scrollState.canScrollForward,
                    modifier = Modifier.pageKeys(state = scrollState, paging = paging, handler = keyHandler),
                    onMove = { isForward ->
                        scope.launch { observation.move(isForward = isForward, snap = paging.snap) }
                    },
                )
            }
        } else {
            null
        },
    ) {
        PaneColumn(
            modifier = Modifier
                .fillMaxSize()
                .paneGesture(observation.gesture)
                .pagedVerticalScroll(state = scrollState, paging = paging, keyHandler = keyHandler)
                .nestedScroll(observation.gesture.listScrolls),
            content = content,
        )
    }
}

private fun Modifier.paneGesture(gesture: PaneGesture): Modifier =
    nestedScroll(gesture).pointerInput(gesture) { with(gesture) { watchTouches() } }
