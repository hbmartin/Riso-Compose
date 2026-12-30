package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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

// The scroll itself. Its key handler is shared with the page buttons, so it doesn't forget the keys it's holding when
// focus leaves the scroll: apply forgetKeysWithoutFocus to whatever contains both.
@Composable
internal fun Modifier.observedVerticalScroll(
    observed: ObservedScroll,
    paging: RisoPaging,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) {
        return pagedVerticalScroll(
            state = observed.scroll,
            paging = paging,
            enabled = false,
            keyHandler = observed.keyHandler,
        )
    }
    val gesture = observed.observation.gesture
    return nestedScroll(gesture)
        .pointerInput(gesture) { with(gesture) { watchTouches() } }
        .pagedVerticalScroll(
            state = observed.scroll,
            paging = paging,
            enabled = true,
            keyHandler = observed.keyHandler,
        )
        .nestedScroll(gesture.listScrolls)
}

internal fun Modifier.forgetKeysWithoutFocus(observed: ObservedScroll): Modifier =
    onFocusChanged { if (!it.hasFocus) observed.keyHandler.clearMovingKeys() }

// An observed scroll with its page buttons below it, at the end.
@Composable
internal fun PagedScrollLayout(
    observed: ObservedScroll,
    paging: RisoPaging,
    pageButtons: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scroll = observed.scroll
    val scope = rememberCoroutineScope()
    val isOverflowing by remember(scroll) { derivedStateOf { scroll.maxValue > 0 } }
    PagedLayout(
        isOverflowing = remember(scroll) { { isOverflowing } },
        modifier = modifier.forgetKeysWithoutFocus(observed),
        buttons = if (pageButtons) {
            {
                PageButtons(
                    hasPrevious = scroll.canScrollBackward,
                    hasNext = scroll.canScrollForward,
                    modifier = Modifier.pageKeys(state = scroll, paging = paging, handler = observed.keyHandler),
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
