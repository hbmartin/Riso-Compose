package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch

// A scroll whose pages a RisoPageState reports and turns: a scaffold pane's, a RisoPagedScroll's, or one that
// risoVerticalScroll gets a page state for. They all go through this, so a page is the same step in each of them.
@Stable
internal data class ObservedScroll(
    val scroll: ScrollState,
    val observation: PageObservation,
    val keyHandler: PageKeyHandler,
)

@Composable
internal fun rememberObservedScroll(
    scroll: ScrollState,
    paging: RisoPaging,
    state: RisoPageState,
    onPageTurn: (Int, RisoPageInfo) -> Unit,
): ObservedScroll {
    val scope = rememberCoroutineScope()
    val observation = observePaging(scroll = scroll, paging = paging, state = state, onPageTurn = onPageTurn)
    return remember(scroll, scope, observation) {
        ObservedScroll(
            scroll = scroll,
            observation = observation,
            keyHandler = PageKeyHandler(state = scroll, scope = scope, observation = observation),
        )
    }
}

@Composable
internal fun Modifier.observedVerticalScroll(
    observed: ObservedScroll,
    paging: RisoPaging,
    enabled: Boolean = true,
): Modifier {
    val gesture = observed.observation.gesture
    return nestedScroll(gesture)
        .pointerInput(gesture) { with(gesture) { watchTouches() } }
        .pagedVerticalScroll(
            state = observed.scroll,
            paging = paging,
            enabled = enabled,
            keyHandler = observed.keyHandler,
        )
        .nestedScroll(gesture.listScrolls)
}

// An observed scroll with its page buttons below it, at the end.
@Composable
internal fun PagedScrollLayout(
    observed: ObservedScroll,
    paging: RisoPaging,
    pageButtons: Boolean,
    modifier: Modifier = Modifier,
    buttonsModifier: Modifier = Modifier,
    minimumContentHeight: Dp = RisoTheme.layout.minimumTouchTarget,
    wholeContentHeight: () -> Int = { 0 },
    content: @Composable () -> Unit,
) {
    val scroll = observed.scroll
    val scope = rememberCoroutineScope()
    val isOverflowing by remember(scroll) { derivedStateOf { scroll.maxValue > 0 } }
    PagedLayout(
        isOverflowing = remember(scroll) { { isOverflowing } },
        modifier = modifier,
        minimumContentHeight = minimumContentHeight,
        wholeContentHeight = wholeContentHeight,
        buttons = if (pageButtons) {
            {
                PageButtons(
                    hasPrevious = scroll.canScrollBackward,
                    hasNext = scroll.canScrollForward,
                    modifier = buttonsModifier.pageKeys(state = scroll, paging = paging, handler = observed.keyHandler),
                    onMove = { isForward ->
                        scope.launch { observed.observation.move(isForward = isForward, snap = paging.snap) }
                    },
                )
            }
        } else {
            null
        },
        content = content,
    )
}
